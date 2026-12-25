import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Sidebar from "./Sidebar";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const { location } = window;

beforeEach(() => {
  logInAs("ADMIN");
  delete window.location;
  window.location = { href: "/dashboard" };
});

afterEach(() => { window.location = location; });

test.each([
  ["Overview", "/dashboard"], ["Users", "/users"], ["Analytics", "/analytics"], ["Trends", "/trends"],
  ["Lectures", "/admin-lectures"], ["Rewards", "/rewards"],
])("%s links to %s", (name, href) => {
  renderPage(<Sidebar />, { route: "/dashboard" });

  expect(screen.getByRole("link", { name })).toHaveAttribute("href", href);
});

test("the Content menu opens and closes", () => {
  renderPage(<Sidebar />, { route: "/dashboard" });
  expect(screen.queryByRole("link", { name: "Create Quiz" })).not.toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Content" }));
  expect(screen.getByRole("link", { name: "Repository" })).toHaveAttribute("href", "/content");
  expect(screen.getByRole("link", { name: "Create Quiz" })).toHaveAttribute("href", "/create-quiz");
  expect(screen.getByRole("link", { name: "Quiz Submissions" })).toHaveAttribute("href", "/quiz-submissions");

  userEvent.click(screen.getByRole("button", { name: "Content" }));
  expect(screen.queryByRole("link", { name: "Create Quiz" })).not.toBeInTheDocument();
});

test.each(["/content", "/create-quiz", "/quiz-submissions"])("the Content menu starts open on %s", (route) => {
  renderPage(<Sidebar />, { route });

  expect(screen.getByRole("link", { name: "Create Quiz" })).toBeInTheDocument();
});

test("Sign Out ends the session", async () => {
  mockApi(api, { "POST /auth/logout": {} });
  renderPage(<Sidebar />);

  userEvent.click(screen.getByRole("button", { name: "Sign Out" }));

  await waitFor(() => expect(window.location.href).toBe("/login"));
  expect(localStorage.getItem("intellecta_role")).toBeNull();
});
