import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useGoogleLogin } from "@react-oauth/google";
import { Route, Routes } from "react-router-dom";
import Swal from "sweetalert2";
import LoginPage from "./Login";
import api from "../../services/api";
import { httpError, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ fire: jest.fn() })); // the real module injects a stylesheet that slows every role query
jest.mock("@react-oauth/google", () => ({ useGoogleLogin: jest.fn() }));

let google;
const openGoogle = jest.fn();

function renderLogin() {
  return renderPage(
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/signup" element={<p>Sign-up page</p>} />
      <Route path="/dashboard" element={<p>Admin home</p>} />
      <Route path="/studentDashboard" element={<p>Student home</p>} />
    </Routes>,
    { route: "/login" }
  );
}

function submitForm() {
  userEvent.paste(screen.getByLabelText("Email"), "sara@example.com");
  userEvent.paste(screen.getByLabelText("Password"), "secret1");
  userEvent.click(screen.getByRole("button", { name: "Login" }));
}

const accepts = (role) => api.post.mockResolvedValue({ status: 200, data: { userId: 7, role, token: "abc" } });

beforeEach(() => {
  Swal.fire.mockResolvedValue({ isConfirmed: true });
  useGoogleLogin.mockImplementation((options) => { google = options; return openGoogle; });
});

test("signs a student in, remembers them and opens the student dashboard", async () => {
  accepts("STUDENT");
  renderLogin();

  submitForm();

  expect(await screen.findByText("Student home")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/auth/login", { email: "sara@example.com", password: "secret1" });
  expect(localStorage.getItem("intellecta_userId")).toBe("7");
  expect(localStorage.getItem("intellecta_role")).toBe("STUDENT");
  expect(localStorage.getItem("intellecta_token")).toBe("abc");
});

test("an admin lands on the admin dashboard", async () => {
  accepts("ADMIN");
  renderLogin();

  submitForm();

  expect(await screen.findByText("Admin home")).toBeInTheDocument();
});

test("wrong credentials are explained and nothing is stored", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  api.post.mockRejectedValue(httpError(401, { message: "Bad credentials" }));
  renderLogin();

  submitForm();

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Login Failed", text: "Bad credentials" })));
  expect(await screen.findByRole("button", { name: "Login" })).toBeEnabled();
  expect(screen.getByLabelText("Email")).toHaveValue("sara@example.com");
  expect(localStorage.getItem("intellecta_token")).toBeNull();
});

test("an unreachable server gives a generic message", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  api.post.mockRejectedValue(new Error("Network Error"));
  renderLogin();

  submitForm();

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ text: "Invalid email or password." })));
  expect(await screen.findByRole("button", { name: "Login" })).toBeEnabled();
});

test("a Google-only account is pointed to the Google button", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  api.post.mockRejectedValue(httpError(400, "This account is linked with Google"));
  renderLogin();

  submitForm();

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Google Account Detected" })));
  expect(await screen.findByRole("button", { name: "Login" })).toBeEnabled();
});

test("Login with Google exchanges Google's token for a session", async () => {
  accepts("STUDENT");
  renderLogin();
  userEvent.click(screen.getByRole("button", { name: "Login with Google" }));
  expect(openGoogle).toHaveBeenCalled();

  act(() => { google.onSuccess({ access_token: "google-token" }); });

  expect(await screen.findByText("Student home")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/auth/google", { idToken: "google-token" });
  expect(localStorage.getItem("intellecta_token")).toBe("abc");
});

test("a rejected Google sign-in stays on the page with the reason", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  api.post.mockRejectedValue(httpError(401, { message: "Token expired" }));
  renderLogin();

  act(() => { google.onSuccess({ access_token: "stale" }); });

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Google Login Failed", text: "Token expired" })));
  expect(await screen.findByRole("button", { name: "Login" })).toBeEnabled();
});

test("Sign up opens the registration page", () => {
  renderLogin();

  userEvent.click(screen.getByRole("button", { name: "Sign up" }));

  expect(screen.getByText("Sign-up page")).toBeInTheDocument();
});
