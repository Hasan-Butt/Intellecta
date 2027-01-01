import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import HomePage from "./HomePage";
import { renderPage } from "../test-utils/renderPage";

const { innerWidth, scrollTo } = window;

const advance = (ms) => act(() => { jest.advanceTimersByTime(ms); });

function renderHome() {
  return renderPage(
    <Routes>
      <Route path="/" element={<HomePage />} />
      <Route path="/login" element={<p>Login page</p>} />
    </Routes>
  );
}

afterEach(() => {
  window.innerWidth = innerWidth;
  window.scrollTo = scrollTo;
  jest.useRealTimers();
});

test.each(["Sign In", "Get Started Free", "Enter the Sanctuary", "Start Your Journey", "Enter the Sanctuary — It's Free"])(
  "%s leads to the login page",
  (name) => {
    renderHome();

    userEvent.click(screen.getByRole("button", { name }));

    expect(screen.getByText("Login page")).toBeInTheDocument();
  }
);

test("presents every feature on a wide screen", () => {
  renderHome();

  for (const title of ["Deep Work, Engineered", "Academic Trajectory", "Notes That Think With You", "Curriculum Architecture",
    "Neutralize Cognitive Leaks", "Mastery, Topic by Topic", "Compete Globally", "Cognitive Performance Intel"]) {
    expect(screen.getByRole("heading", { name: title })).toBeInTheDocument();
  }
});

test("shows one feature at a time on a phone, chosen with the dots", async () => {
  jest.useFakeTimers();
  window.innerWidth = 400;
  renderHome();
  expect(screen.getByRole("heading", { name: "Deep Work, Engineered" })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Compete Globally" })).not.toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Go to slide 7" }));
  // Leaves the auto-advance on the stopped clock while the old slide animates out in real time.
  jest.useRealTimers();

  expect(await screen.findByRole("heading", { name: "Compete Globally" }, { timeout: 10000 })).toBeInTheDocument();
});

test("the screenshot tour steps both ways and wraps around", () => {
  jest.useFakeTimers();
  renderHome();
  expect(screen.getByRole("img", { name: "Screenshot 1" })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Previous screenshot" }));
  advance(1000);
  expect(screen.getByRole("img", { name: "Screenshot 8" })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Go to screenshot 3" }));
  advance(1000);
  expect(screen.getByRole("img", { name: "Screenshot 3" })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Next screenshot" }));
  advance(1000);
  expect(screen.getByRole("img", { name: "Screenshot 4" })).toBeInTheDocument();
});

test("the screenshot tour advances by itself every seven seconds", () => {
  jest.useFakeTimers();
  renderHome();
  advance(6900);
  expect(screen.queryByRole("img", { name: "Screenshot 2" })).not.toBeInTheDocument();

  advance(200);

  expect(screen.getByRole("img", { name: "Screenshot 2" })).toBeInTheDocument();
});

test("a section link scrolls to its section", async () => {
  window.scrollTo = jest.fn();
  renderHome();

  userEvent.click(screen.getByRole("link", { name: "Features" }));

  await waitFor(() => expect(window.scrollTo).toHaveBeenCalledWith({ top: -80, behavior: "smooth" }));
});

test("the footer links into the app", () => {
  renderHome();

  expect(screen.getByRole("link", { name: "Coverage Tracker" })).toHaveAttribute("href", "/coverage");
  expect(screen.getByRole("link", { name: "Quizzes" })).toHaveAttribute("href", "/quiz");
  expect(screen.getByRole("link", { name: "Study Schedule" })).toHaveAttribute("href", "/schedule");
});
