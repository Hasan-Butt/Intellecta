import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useLocation } from "react-router-dom";
import Navbar from "./Navbar";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";
import { invalidateUserCache } from "../../utils/userCache";

jest.mock("../../services/api");

const { location } = window;

const notifications = [
  { id: 1, type: "QUIZ", title: "New quiz", message: "Algebra is open", targetUrl: "/quiz", read: false },
  { id: 2, type: "LECTURE", title: "New lecture", message: "Graphs", targetUrl: "/lectures", read: false },
  { id: 3, type: "INFO", title: "Welcome", message: "Hello", targetUrl: null, read: true },
];

function Path() {
  return <p data-testid="path">{useLocation().pathname}</p>;
}

function renderNavbar(route = "/notes") {
  return renderPage(<><Navbar /><Path /></>, { route });
}

const path = () => screen.getByTestId("path").textContent;
const bell = () => screen.getByRole("button", { name: "View Notifications" });

beforeEach(() => {
  invalidateUserCache();
  logInAs();
  delete window.location;
  window.location = { href: "/notes" };
});

afterEach(() => {
  window.location = location;
  jest.useRealTimers();
});

test("the profile menu shows the signed-in user and leads to the settings", async () => {
  mockApi(api, { "GET /users/7/profile": { username: "Sara Khan", email: "sara@example.com", bio: "Physics major" } });
  renderNavbar();
  expect(await screen.findByText("SK")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Toggle Profile Menu" }));
  expect(screen.getByRole("heading", { name: "Sara Khan" })).toBeInTheDocument();
  expect(screen.getByText("sara@example.com")).toBeInTheDocument();
  expect(screen.getByText("Physics major")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Account Settings" }));
  expect(path()).toBe("/settings");
  expect(screen.queryByText("sara@example.com")).not.toBeInTheDocument();
});

test("reloads the profile when another part of the app changes it", async () => {
  let username = "Sara Khan";
  mockApi(api, { "GET /users/7/profile": () => ({ username }) });
  renderNavbar();
  await screen.findByText("SK");

  username = "Ali Raza";
  act(() => { window.dispatchEvent(new Event("userDataUpdated")); });

  expect(await screen.findByText("AR")).toBeInTheDocument();
});

test("search on a student page finds student pages only, and Enter opens the first match", async () => {
  mockApi(api);
  renderNavbar("/notes");
  const search = screen.getByPlaceholderText("Search");

  userEvent.type(search, "quiz");
  expect(screen.getByRole("button", { name: /Attempt Quiz/ })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: /Create New Quiz/ })).not.toBeInTheDocument();

  userEvent.type(search, "{enter}");
  expect(path()).toBe("/quiz");
  expect(search).toHaveValue("");
  await screen.findByText("SA");
});

test("search on an admin page finds admin pages", async () => {
  mockApi(api);
  renderNavbar("/dashboard");

  userEvent.type(screen.getByPlaceholderText("Search"), "quiz");
  expect(screen.queryByRole("button", { name: /Attempt Quiz/ })).not.toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: /Create New Quiz/ }));

  expect(path()).toBe("/create-quiz");
  await screen.findByText("SA");
});

test("opening a notification marks it read and goes to its page", async () => {
  mockApi(api, { "GET /notifications": notifications, "PUT /notifications/1/read": {} });
  renderNavbar();
  await waitFor(() => expect(bell()).toHaveTextContent("2"));

  userEvent.click(bell());
  userEvent.click(screen.getByText("Algebra is open"));

  await waitFor(() => expect(path()).toBe("/quiz"));
  expect(api.put).toHaveBeenCalledWith("/notifications/1/read");
  expect(bell()).toHaveTextContent("1");
  expect(screen.queryByText("Algebra is open")).not.toBeInTheDocument();
});

test("a notification that could not be marked read stays unread", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /notifications": notifications, "PUT /notifications/1/read": new Error("offline") });
  renderNavbar();
  await waitFor(() => expect(bell()).toHaveTextContent("2"));

  userEvent.click(bell());
  userEvent.click(screen.getByText("Algebra is open"));

  await waitFor(() => expect(logged).toHaveBeenCalledWith("Failed to mark notification read:", expect.any(Error)));
  expect(bell()).toHaveTextContent("2");
});

test("Mark all read clears the badge but keeps the list", async () => {
  mockApi(api, { "GET /notifications": notifications, "PUT /notifications/read-all": {} });
  renderNavbar();
  await waitFor(() => expect(bell()).toHaveTextContent("2"));

  userEvent.click(bell());
  userEvent.click(screen.getByRole("button", { name: "Mark all read" }));

  await waitFor(() => expect(bell()).toHaveTextContent(""));
  expect(screen.queryByRole("button", { name: "Mark all read" })).not.toBeInTheDocument();
  expect(screen.getByText("New quiz")).toBeInTheDocument();
});

test("says so when there are no notifications, and closes on an outside click", async () => {
  mockApi(api);
  renderNavbar();
  await screen.findByText("SA");

  userEvent.click(bell());
  expect(screen.getByText("All caught up!")).toBeInTheDocument();

  userEvent.click(screen.getByTestId("path"));
  expect(screen.queryByText("All caught up!")).not.toBeInTheDocument();
});

test("checks for new notifications every minute", async () => {
  jest.useFakeTimers();
  let list = [];
  mockApi(api, { "GET /notifications": () => list });
  renderNavbar();
  await screen.findByText("SA");
  expect(bell()).toHaveTextContent("");

  list = notifications;
  act(() => { jest.advanceTimersByTime(60000); });

  await waitFor(() => expect(bell()).toHaveTextContent("2"));
});

test("Logout ends the session", async () => {
  mockApi(api, { "POST /auth/logout": {} });
  renderNavbar();
  await screen.findByText("SA");

  userEvent.click(screen.getByRole("button", { name: "Toggle Profile Menu" }));
  userEvent.click(screen.getByRole("button", { name: "Logout" }));

  await waitFor(() => expect(window.location.href).toBe("/login"));
  expect(localStorage.getItem("intellecta_userId")).toBeNull();
});

test("the mobile menu navigates and closes", async () => {
  mockApi(api);
  renderNavbar();
  await screen.findByText("SA");

  userEvent.click(screen.getByRole("button", { name: "Toggle Navigation Menu" }));
  userEvent.click(screen.getByRole("button", { name: "Coverage Tracker" }));

  expect(path()).toBe("/coverage");
  expect(screen.queryByRole("button", { name: "Coverage Tracker" })).not.toBeInTheDocument();
});
