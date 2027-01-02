import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import HomePage from "./HomePage";
import { renderPage } from "../test-utils/renderPage";

jest.mock("../components/landing/HeroScene", () => ({ __esModule: true, default: jest.fn() }));

const { matchMedia } = window;
const { getContext } = HTMLCanvasElement.prototype;

function renderHome() {
  return renderPage(
    <Routes>
      <Route path="/" element={<HomePage />} />
      <Route path="/login" element={<p>Login page</p>} />
      <Route path="/signup" element={<p>Sign up page</p>} />
    </Routes>
  );
}

/** A large screen with a mouse and WebGL, which is what the 3D hero asks for. */
function largeScreen() {
  window.matchMedia = (query) => ({ ...matchMedia(query), matches: query.includes("min-width: 1024px") });
  HTMLCanvasElement.prototype.getContext = () => ({ getExtension: () => null });
}

const HeroScene = () => jest.requireMock("../components/landing/HeroScene").default;

beforeEach(() => {
  HTMLCanvasElement.prototype.getContext = () => null;
});

afterEach(() => {
  window.matchMedia = matchMedia;
  HTMLCanvasElement.prototype.getContext = getContext;
  delete navigator.connection;
  jest.useRealTimers();
});

test.each(["Sign up", "Sign up for free", "Create your account"])("%s leads to the sign up page", (name) => {
  renderHome();
  userEvent.click(screen.getByRole("link", { name }));
  expect(screen.getByText("Sign up page")).toBeInTheDocument();
});

test.each([["the navigation", 0], ["the hero", 1]])("Log in from %s leads to the login page", (_, i) => {
  renderHome();
  userEvent.click(screen.getAllByRole("link", { name: "Log in" })[i]);
  expect(screen.getByText("Login page")).toBeInTheDocument();
});

test("the section links point at sections that exist", () => {
  const { container } = renderHome();
  const nav = screen.getByRole("navigation", { name: "Page sections" });

  const targets = within(nav).getAllByRole("link").map((link) => link.getAttribute("href"));

  expect(targets).toEqual(["#features", "#how-it-works", "#rewards"]);
  // eslint-disable-next-line testing-library/no-container, testing-library/no-node-access -- ids have no role
  for (const id of targets) expect(container.querySelector(id)).toBeInTheDocument();
});

test("the footer links into the app", () => {
  renderHome();
  const footer = within(screen.getByRole("navigation", { name: "Footer" }));

  expect(footer.getByRole("link", { name: "Coverage Tracker" })).toHaveAttribute("href", "/coverage");
  expect(footer.getByRole("link", { name: "Quizzes" })).toHaveAttribute("href", "/quiz");
  expect(footer.getByRole("link", { name: "Study Schedule" })).toHaveAttribute("href", "/schedule");
});

test("every app picture says what it shows and loads only when needed", () => {
  renderHome();
  const pictures = screen.getAllByRole("img");

  expect(pictures).toHaveLength(4);
  for (const picture of pictures) {
    expect(picture.getAttribute("alt").length).toBeGreaterThan(15);
    expect(picture).toHaveAttribute("loading", "lazy");
  }
});

test("the page is playful without changing the visitor's own theme", () => {
  localStorage.setItem("intellecta_theme", "dark");
  const { container } = renderHome();
  // eslint-disable-next-line testing-library/no-node-access -- the theme is a class on the outer element
  expect(container.firstChild).toHaveClass("playful");
  expect(localStorage.getItem("intellecta_theme")).toBe("dark");
});

test("clicking the mascot gives one tip after the other and starts again", async () => {
  renderHome();
  const mascot = screen.getByRole("button", { name: /study tip/ });
  expect(screen.getByText(/Click me for a study tip/)).toBeInTheDocument();

  userEvent.click(mascot);
  expect(await screen.findByText(/Explain it out loud/)).toBeInTheDocument();
  userEvent.click(mascot);
  expect(await screen.findByText(/Phone in another room/)).toBeInTheDocument();
  userEvent.click(mascot);
  userEvent.click(mascot);
  userEvent.click(mascot);
  expect(await screen.findByText(/Explain it out loud/)).toBeInTheDocument();
});

describe("the 3D hero", () => {
  const waitForIdle = async () => {
    await act(async () => { jest.advanceTimersByTime(1500); });
    jest.useRealTimers();
    await act(async () => {});
  };

  beforeEach(() => {
    jest.useFakeTimers();
    HeroScene().mockImplementation(() => <p>3D scene</p>);
  });

  test("loads after the page on a large screen", async () => {
    largeScreen();
    renderHome();
    expect(screen.queryByText("3D scene")).not.toBeInTheDocument();

    await waitForIdle();

    expect(await screen.findByText("3D scene")).toBeInTheDocument();
  });

  test.each([
    ["on a small screen, or with reduced motion", () => { window.matchMedia = matchMedia; }],
    ["without WebGL", () => { HTMLCanvasElement.prototype.getContext = () => null; }],
    ["when the visitor saves data", () => { navigator.connection = { saveData: true }; }],
  ])("is not loaded %s", async (_, limit) => {
    largeScreen();
    limit();
    renderHome();

    await waitForIdle();

    expect(HeroScene()).not.toHaveBeenCalled();
    expect(screen.getByRole("button", { name: /study tip/ })).toBeInTheDocument();
  });

  test("leaves the drawing in place when it crashes", async () => {
    jest.spyOn(console, "error").mockImplementation(() => {});
    HeroScene().mockImplementation(() => { throw new Error("no WebGL"); });
    largeScreen();
    renderHome();

    await waitForIdle();

    await waitFor(() => expect(HeroScene()).toHaveBeenCalled());
    expect(screen.getByRole("button", { name: /study tip/ })).toBeInTheDocument();
    expect(screen.getByRole("heading", { level: 1 })).toBeInTheDocument();
  });
});
