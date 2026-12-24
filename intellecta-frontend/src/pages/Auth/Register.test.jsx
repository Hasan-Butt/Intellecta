import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import Swal from "sweetalert2";
import RegisterPage from "./Register";
import api from "../../services/api";
import { httpError, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ fire: jest.fn() })); // the real module injects a stylesheet that slows every role query

function renderRegister() {
  return renderPage(
    <Routes>
      <Route path="/signup" element={<RegisterPage />} />
      <Route path="/login" element={<p>Login page</p>} />
      <Route path="/studentDashboard" element={<p>Student home</p>} />
    </Routes>,
    { route: "/signup" }
  );
}

function fillIn({ password = "secret1", confirm = password } = {}) {
  userEvent.paste(screen.getByLabelText("Username"), "sara");
  userEvent.paste(screen.getByLabelText("Email"), "sara@example.com");
  userEvent.paste(screen.getByLabelText("Password"), password);
  userEvent.paste(screen.getByLabelText("Confirm Password"), confirm);
}

const submit = () => userEvent.click(screen.getByRole("button", { name: "Create Account" }));

beforeEach(() => Swal.fire.mockResolvedValue({ isConfirmed: true }));

test("creates the account and moves on to the student dashboard", async () => {
  api.post.mockResolvedValue({ status: 200, data: { userId: 7, role: "STUDENT", token: "abc" } });
  renderRegister();
  fillIn();

  submit();

  expect(await screen.findByText("Student home")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/auth/register", {
    username: "sara", email: "sara@example.com", password: "secret1", confirmPassword: "secret1",
  });
  expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ icon: "success" }));
});

test("different passwords are caught before anything is sent", async () => {
  renderRegister();
  fillIn({ password: "secret1", confirm: "secret2" });
  expect(screen.getByText("Passwords do not match")).toBeInTheDocument();

  submit();

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Passwords Don't Match" })));
  expect(api.post).not.toHaveBeenCalled();
});

test("a password under six characters is refused", async () => {
  renderRegister();
  fillIn({ password: "abc12" });

  submit();

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Password Too Short" })));
  expect(api.post).not.toHaveBeenCalled();
});

test("rates the password while it is typed", () => {
  renderRegister();
  const password = screen.getByLabelText("Password");

  for (const [value, label] of [["abc", "Too short"], ["abcdef", "Weak"], ["abcdefgh", "Fair"], ["Abcdefg1", "Strong"]]) {
    userEvent.clear(password);
    userEvent.paste(password, value);
    expect(screen.getByText(label)).toBeInTheDocument();
  }
});

test("shows the server's reason when registration fails and keeps the form", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  api.post.mockRejectedValue(httpError(409, { message: "Email already registered" }));
  renderRegister();
  fillIn();

  submit();

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Registration Failed", text: "Email already registered" })));
  expect(await screen.findByRole("button", { name: "Create Account" })).toBeEnabled();
  expect(screen.getByLabelText("Email")).toHaveValue("sara@example.com");
});

test("Log in returns to the login page", () => {
  renderRegister();

  userEvent.click(screen.getByRole("button", { name: "Log in" }));

  expect(screen.getByText("Login page")).toBeInTheDocument();
});
