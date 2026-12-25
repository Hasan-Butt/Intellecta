import { screen, waitFor } from "@testing-library/react";
import { Route, Routes } from "react-router-dom";
import ProtectedRoute from "./ProtectedRoute";
import * as pwa from "../utils/pwa";
import { browserTimeZone } from "../utils/timeZone";
import api from "../services/api";
import { httpError, mockApi, renderPage } from "../test-utils/renderPage";

jest.mock("../services/api");

const { location } = window;

function renderGuarded(allowedRoles) {
  return renderPage(
    <Routes>
      <Route element={<ProtectedRoute allowedRoles={allowedRoles} />}>
        <Route path="/secret" element={<p>Secret page</p>} />
      </Route>
      <Route path="/login" element={<p>Login page</p>} />
      <Route path="/dashboard" element={<p>Admin home</p>} />
      <Route path="/studentDashboard" element={<p>Student home</p>} />
    </Routes>,
    { route: "/secret" }
  );
}

beforeEach(() => {
  delete window.location;
  window.location = { href: "/secret" };
});

afterEach(() => { window.location = location; });

test("shows the page only once the server has confirmed the user", async () => {
  mockApi(api, { "GET /auth/me": { userId: 7, role: "STUDENT" } });
  renderGuarded(["STUDENT"]);

  expect(screen.getByText("Verifying security credentials...")).toBeInTheDocument();
  expect(screen.queryByText("Secret page")).not.toBeInTheDocument();

  expect(await screen.findByText("Secret page")).toBeInTheDocument();
  expect(localStorage.getItem("intellecta_userId")).toBe("7");
  expect(localStorage.getItem("intellecta_role")).toBe("STUDENT");
});

test("opens the page in the theme saved to the account", async () => {
  mockApi(api, { "GET /auth/me": { userId: 7, role: "STUDENT", theme: "playful" } });
  renderGuarded(["STUDENT"]);

  expect(await screen.findByText("Secret page")).toBeInTheDocument();
  expect(document.documentElement).toHaveClass("playful");
});

test("reports the browser's time zone before the page asks for its numbers", async () => {
  let saved;
  mockApi(api, { "GET /auth/me": { userId: 7, role: "STUDENT", timeZone: null } });
  api.put.mockReturnValue(new Promise((resolve) => { saved = resolve; }));
  renderGuarded(["STUDENT"]);

  await waitFor(() => expect(api.put).toHaveBeenCalledWith("/users/7/profile", { timeZone: browserTimeZone() }));
  expect(screen.queryByText("Secret page")).not.toBeInTheDocument();
  saved({});
  expect(await screen.findByText("Secret page")).toBeInTheDocument();
});

test("opens the page even if the time zone cannot be saved", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, {
    "GET /auth/me": { userId: 7, role: "STUDENT", timeZone: null },
    "PUT /users/7/profile": httpError(500),
  });
  renderGuarded(["STUDENT"]);

  expect(await screen.findByText("Secret page")).toBeInTheDocument();
});

test("trusts the server's role, not the one in localStorage", async () => {
  localStorage.setItem("intellecta_role", "ADMIN");
  mockApi(api, { "GET /auth/me": { userId: 7, role: "STUDENT" } });
  renderGuarded(["ADMIN"]);

  expect(await screen.findByText("Student home")).toBeInTheDocument();
  expect(localStorage.getItem("intellecta_role")).toBe("STUDENT");
});

test("sends an admin away from student pages to the admin home", async () => {
  mockApi(api, { "GET /auth/me": { userId: 1, role: "ADMIN" } });
  renderGuarded(["STUDENT"]);

  expect(await screen.findByText("Admin home")).toBeInTheDocument();
});

test("without allowedRoles any signed-in user may enter", async () => {
  mockApi(api, { "GET /auth/me": { userId: 1, role: "ADMIN" } });
  renderGuarded(undefined);

  expect(await screen.findByText("Secret page")).toBeInTheDocument();
});

test("an expired session is cleared and sent to the login page", async () => {
  localStorage.setItem("intellecta_token", "old");
  mockApi(api, { "GET /auth/me": httpError(401), "POST /auth/logout": {} });
  renderGuarded(["STUDENT"]);

  expect(await screen.findByText("Login page")).toBeInTheDocument();
  await waitFor(() => expect(localStorage.getItem("intellecta_token")).toBeNull());
});

test("a failed check keeps this device's reminders on", async () => {
  const unsubscribe = jest.spyOn(pwa, "unsubscribeFromPush");
  mockApi(api, { "GET /auth/me": new Error("timeout"), "POST /auth/logout": {} });
  renderGuarded(["STUDENT"]);

  expect(await screen.findByText("Login page")).toBeInTheDocument();
  await waitFor(() => expect(api.post).toHaveBeenCalledWith("/auth/logout"));
  expect(unsubscribe).not.toHaveBeenCalled();
});
