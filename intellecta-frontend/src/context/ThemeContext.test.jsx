import { useState } from "react";
import fs from "fs";
import path from "path";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { THEMES, ThemeProvider, useTheme } from "./ThemeContext";
import api from "../services/api";
import { httpError, logInAs, mockApi } from "../test-utils/renderPage";

jest.mock("../services/api");

const root = document.documentElement;

const Controls = () => {
  const { theme, setTheme, toggleTheme, applyAccountTheme } = useTheme();
  const [failed, setFailed] = useState(false);
  return (
    <>
      <p>theme: {theme}</p>
      <button onClick={toggleTheme}>toggle</button>
      <button onClick={() => setTheme("neon")}>invalid</button>
      <button onClick={() => setTheme("playful").catch(() => setFailed(true))}>playful</button>
      <button onClick={() => applyAccountTheme("7", "playful")}>account 7 has playful</button>
      <button onClick={() => applyAccountTheme("7", null)}>account 7 has none</button>
      {failed && <p>not saved</p>}
    </>
  );
};

const renderControls = () => render(<ThemeProvider><Controls /></ThemeProvider>);

const deviceIsDark = () => {
  window.matchMedia = () => ({ matches: true, addEventListener: () => {}, removeEventListener: () => {} });
};

const realMatchMedia = window.matchMedia;

beforeEach(() => {
  root.className = "";
  root.removeAttribute("data-theme");
});

afterEach(() => {
  window.matchMedia = realMatchMedia;
});

test("new users get light mode even on a device set to dark", () => {
  deviceIsDark();
  renderControls();

  expect(screen.getByText("theme: light")).toBeInTheDocument();
  expect(root).not.toHaveClass("dark");
});

test("a saved dark choice is kept", () => {
  localStorage.setItem("intellecta_theme", "dark");
  renderControls();

  expect(screen.getByText("theme: dark")).toBeInTheDocument();
  expect(root).toHaveClass("dark");
});

test("toggling switches the page and is remembered after a reload", () => {
  const { unmount } = renderControls();
  userEvent.click(screen.getByText("toggle"));
  expect(root).toHaveClass("dark");

  unmount();
  renderControls();
  expect(screen.getByText("theme: dark")).toBeInTheDocument();

  userEvent.click(screen.getByText("toggle"));
  expect(root).not.toHaveClass("dark");
  expect(localStorage.getItem("intellecta_theme")).toBe("light");
});

test("an unknown theme is ignored", () => {
  renderControls();
  userEvent.click(screen.getByText("invalid"));

  expect(screen.getByText("theme: light")).toBeInTheDocument();
});

test("only one theme is on at a time", () => {
  localStorage.setItem("intellecta_theme", "dark");
  renderControls();
  userEvent.click(screen.getByText("playful"));

  for (const element of [root, document.body]) {
    expect(element).toHaveClass("playful");
    expect(element).not.toHaveClass("dark");
    expect(element).toHaveAttribute("data-theme", "playful");
  }

  userEvent.click(screen.getByText("toggle"));
  expect(root).toHaveClass("dark");
  expect(root).not.toHaveClass("playful");
});

describe("saved per user", () => {
  test("a signed-in user's choice goes to their account", async () => {
    logInAs("STUDENT");
    mockApi(api, { "PUT /users/7/profile": {} });
    renderControls();
    userEvent.click(screen.getByText("playful"));

    expect(await screen.findByText("theme: playful")).toBeInTheDocument();
    expect(api.put).toHaveBeenCalledWith("/users/7/profile", { theme: "playful" });
  });

  test("a visitor's choice stays on this browser", () => {
    renderControls();
    userEvent.click(screen.getByText("playful"));

    expect(localStorage.getItem("intellecta_theme")).toBe("playful");
    expect(api.put).not.toHaveBeenCalled();
  });

  test("a failed save is reported but the theme still changes", async () => {
    logInAs("STUDENT");
    mockApi(api, { "PUT /users/7/profile": httpError(500) });
    renderControls();
    userEvent.click(screen.getByText("playful"));

    expect(await screen.findByText("not saved")).toBeInTheDocument();
    expect(root).toHaveClass("playful");
  });

  test("the account's theme wins over what this browser had", () => {
    localStorage.setItem("intellecta_theme", "dark");
    renderControls();
    userEvent.click(screen.getByText("account 7 has playful"));

    expect(screen.getByText("theme: playful")).toBeInTheDocument();
    expect(api.put).not.toHaveBeenCalled();
  });

  test("the next person on this browser does not inherit a theme", () => {
    localStorage.setItem("intellecta_theme", "playful");
    localStorage.setItem("intellecta_theme_user", "3");
    logInAs("STUDENT");
    renderControls();
    userEvent.click(screen.getByText("account 7 has none"));

    expect(screen.getByText("theme: light")).toBeInTheDocument();
    expect(api.put).not.toHaveBeenCalled();
  });

  test("a dark choice made before themes were saved to accounts is kept", () => {
    localStorage.setItem("intellecta_theme", "dark");
    logInAs("STUDENT");
    mockApi(api, { "PUT /users/7/profile": {} });
    renderControls();
    userEvent.click(screen.getByText("account 7 has none"));

    expect(screen.getByText("theme: dark")).toBeInTheDocument();
    expect(api.put).toHaveBeenCalledWith("/users/7/profile", { theme: "dark" });
  });
});

// theme.js runs before React, so it alone decides what is painted first.
describe("before React loads", () => {
  const readPublic = (file) => fs.readFileSync(path.resolve(__dirname, "../../public", file), "utf8");
  const runHeadScript = () => {
    document.head.innerHTML = '<meta name="theme-color" content="#F9F9FF">';
    // eslint-disable-next-line no-new-func
    new Function(readPublic("theme.js"))();
  };

  test("the page waits for the theme before it paints", () => {
    const page = new DOMParser().parseFromString(readPublic("index.html"), "text/html");
    const script = page.head.querySelector('script[src$="/theme.js"]');

    expect(script).not.toBeNull();
    expect(script.async || script.defer).toBe(false);
  });

  test("a new user on a dark device sees no dark flash", () => {
    deviceIsDark();
    runHeadScript();

    expect(root).not.toHaveClass("dark");
    expect(root).toHaveAttribute("data-theme", "light");
  });

  test("a user who chose dark sees no light flash", () => {
    localStorage.setItem("intellecta_theme", "dark");
    runHeadScript();

    expect(root).toHaveClass("dark");
    expect(document.querySelector('meta[name="theme-color"]')).toHaveAttribute("content", "#121118");
  });

  test.each(Object.entries(THEMES))("%s is painted from the first moment", (theme, colour) => {
    localStorage.setItem("intellecta_theme", theme);
    runHeadScript();

    expect(root).toHaveAttribute("data-theme", theme);
    expect(root.classList.contains("playful")).toBe(theme === "playful");
    expect(document.querySelector('meta[name="theme-color"]')).toHaveAttribute("content", colour);
  });
});
