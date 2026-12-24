import fs from "fs";
import path from "path";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ThemeProvider, useTheme } from "./ThemeContext";

const root = document.documentElement;

const Controls = () => {
  const { theme, setTheme, toggleTheme } = useTheme();
  return (
    <>
      <p>theme: {theme}</p>
      <button onClick={toggleTheme}>toggle</button>
      <button onClick={() => setTheme("neon")}>invalid</button>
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

// The script in index.html runs before React, so it alone decides what is painted first.
describe("before React loads", () => {
  const runHeadScript = () => {
    const html = fs.readFileSync(path.resolve(__dirname, "../../public/index.html"), "utf8");
    const page = new DOMParser().parseFromString(html, "text/html");
    const script = [...page.querySelectorAll("script")].find((s) => s.textContent.includes("intellecta_theme"));
    document.head.innerHTML = '<meta name="theme-color" content="#F9F9FF">';
    // eslint-disable-next-line no-new-func
    new Function(script.textContent)();
  };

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
});
