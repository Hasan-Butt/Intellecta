import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import StudentSidebar from "./StudentSidebar";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";
import { invalidateUserCache } from "../../utils/userCache";

jest.mock("../../services/api");

const { location } = window;

beforeEach(() => {
  invalidateUserCache();
  logInAs();
  delete window.location;
  window.location = { href: "/notes" };
});

afterEach(() => { window.location = location; });

test("shows the student's name and level", async () => {
  mockApi(api, { "GET /dashboard/user/7": { level: 5, levelTitle: "Apprentice", xpProgressPct: 40 } });
  renderPage(<StudentSidebar />, { route: "/notes" });

  expect(await screen.findByText("Level 5 Apprentice")).toBeInTheDocument();
  expect(screen.getByText("Sara")).toBeInTheDocument();
});

test("updates the level after the student earns XP", async () => {
  let level = 1;
  mockApi(api, { "GET /dashboard/user/7": () => ({ level, levelTitle: "Beginner" }) });
  renderPage(<StudentSidebar />);
  await screen.findByText("Sara");

  level = 2;
  act(() => { window.dispatchEvent(new Event("userDataUpdated")); });

  expect(await screen.findByText("Level 2 Beginner")).toBeInTheDocument();
});

test("falls back to a beginner profile when nothing can be loaded", async () => {
  mockApi(api, { "GET /users/7/profile": new Error("offline"), "GET /dashboard/user/7": new Error("offline") });
  renderPage(<StudentSidebar />);

  await waitFor(() => expect(api.get).toHaveBeenCalledWith("/dashboard/user/7"));
  expect(screen.getByText("Level 1 Beginner")).toBeInTheDocument();
  expect(screen.getByText("Scholar")).toBeInTheDocument();
});

test("links to every student page", async () => {
  mockApi(api);
  renderPage(<StudentSidebar />, { route: "/studentDashboard" });
  await screen.findByText("Sara");
  userEvent.click(screen.getByRole("button", { name: "Quiz" }));
  userEvent.click(screen.getByRole("button", { name: "Analytics" }));

  const links = Object.fromEntries(screen.getAllByRole("link").map((a) => [a.textContent, a.getAttribute("href")]));
  expect(links).toMatchObject({
    Home: "/studentDashboard", "Study Schedule": "/schedule", "Focus Sessions": "/focus", "All Notes": "/notes",
    "Video Lectures": "/lectures", "Subject Folders": "/folders", "Attempt Quiz": "/quiz", "Quiz Results": "/results",
    "Coverage Tracker": "/coverage", "Focus Analytics": "/focusSession", "Distraction Logs": "/distractions",
    Leaderboard: "/leaderboard", Achievements: "/achievements", Settings: "/settings",
  });
});

test("opens the menu that holds the current page, and only that one", async () => {
  mockApi(api);
  renderPage(<StudentSidebar />, { route: "/results" });
  await screen.findByText("Sara");

  expect(screen.getByRole("link", { name: "Quiz Results" })).toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Focus Analytics" })).not.toBeInTheDocument();
});

test("Help shows the support contact until the student clicks elsewhere", async () => {
  mockApi(api);
  renderPage(<StudentSidebar />);
  await screen.findByText("Sara");

  userEvent.click(screen.getByRole("button", { name: "Help" }));
  expect(screen.getByText("Support Portal")).toBeInTheDocument();

  userEvent.click(screen.getByText("Sara"));
  expect(screen.queryByText("Support Portal")).not.toBeInTheDocument();
});

test("Logout ends the session", async () => {
  mockApi(api, { "POST /auth/logout": {} });
  renderPage(<StudentSidebar />);
  await screen.findByText("Sara");

  userEvent.click(screen.getByRole("button", { name: "Logout" }));

  await waitFor(() => expect(window.location.href).toBe("/login"));
  expect(localStorage.getItem("intellecta_userId")).toBeNull();
});
