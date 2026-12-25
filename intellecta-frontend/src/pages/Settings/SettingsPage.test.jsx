/* eslint-disable testing-library/no-container, testing-library/no-node-access -- the page has controls with no label or role */
import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import SettingsPage from "./SettingsPage";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ __esModule: true, default: { fire: jest.fn() } }));

const profile = {
  username: "Sara",
  email: "sara@example.com",
  bio: "Physics major",
  avatarUrl: "https://files.test/me.png",
  hasPassword: true,
  studyReminders: true,
  achievementAlerts: false,
  weeklyReports: false,
};

const openTab = async (name) => userEvent.click(await screen.findByRole("button", { name }));

function typePasswords(container, current, next, confirm) {
  const inputs = container.querySelectorAll('input[type="password"]');
  [current, next, confirm].forEach((value, i) => userEvent.type(inputs[i], value));
}

beforeEach(() => logInAs("STUDENT"));

test("shows the student's profile", async () => {
  mockApi(api, { "GET /users/7/profile": profile });
  renderPage(<SettingsPage />);

  expect(await screen.findByDisplayValue("Sara")).toBeInTheDocument();
  expect(screen.getByDisplayValue("Physics major")).toBeInTheDocument();
  expect(screen.getByText("sara@example.com")).toBeInTheDocument();
});

test("saves profile and notification changes together, without the email", async () => {
  mockApi(api, { "GET /users/7/profile": profile, "PUT /users/7/profile": {} });
  renderPage(<SettingsPage />);

  userEvent.type(await screen.findByDisplayValue("Physics major"), " and runner");
  userEvent.click(screen.getByTitle("Use Initials"));
  await openTab("Preferences");
  userEvent.click(screen.getByRole("button", { name: "Toggle Weekly Reports" }));
  userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

  expect(await screen.findByRole("button", { name: "Changes Saved" })).toBeInTheDocument();
  expect(api.put).toHaveBeenCalledWith("/users/7/profile", {
    username: "Sara",
    bio: "Physics major and runner",
    avatarUrl: "",
    studyReminders: true,
    achievementAlerts: false,
    weeklyReports: true,
  });
});

test("shows the server's reason when the profile is rejected", async () => {
  mockApi(api, {
    "GET /users/7/profile": profile,
    "PUT /users/7/profile": httpError(400, { message: "Username already taken" }),
  });
  renderPage(<SettingsPage />);

  userEvent.click(await screen.findByRole("button", { name: "Save Changes" }));

  expect(await screen.findByText("Username already taken")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Save Changes" })).toBeEnabled();
});

test("changes the password and clears the form", async () => {
  mockApi(api, { "GET /users/7/profile": profile, "PUT /users/7/password": {} });
  const { container } = renderPage(<SettingsPage />);
  await openTab("Security");
  expect(screen.getByRole("button", { name: "Update Password" })).toBeDisabled();

  typePasswords(container, "old-pass", "new-pass", "new-pass");
  userEvent.click(screen.getByRole("button", { name: "Update Password" }));

  expect(await screen.findByRole("button", { name: "Password Updated" })).toBeInTheDocument();
  expect(api.put).toHaveBeenCalledWith("/users/7/password", { currentPassword: "old-pass", newPassword: "new-pass" });
  container.querySelectorAll('input[type="password"]').forEach((input) => expect(input).toHaveValue(""));
});

test("does not send a new password that was typed differently twice", async () => {
  mockApi(api, { "GET /users/7/profile": profile });
  const { container } = renderPage(<SettingsPage />);
  await openTab("Security");

  typePasswords(container, "old-pass", "new-pass", "new-pas");
  userEvent.click(screen.getByRole("button", { name: "Update Password" }));

  expect(screen.getByText("New passwords do not match")).toBeInTheDocument();
  expect(api.put).not.toHaveBeenCalled();
});

test("a wrong current password is reported", async () => {
  mockApi(api, {
    "GET /users/7/profile": profile,
    "PUT /users/7/password": httpError(400, { message: "Current password is incorrect" }),
  });
  const { container } = renderPage(<SettingsPage />);
  await openTab("Security");

  typePasswords(container, "wrong", "new-pass", "new-pass");
  userEvent.click(screen.getByRole("button", { name: "Update Password" }));

  expect(await screen.findByText("Current password is incorrect")).toBeInTheDocument();
  expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ icon: "error", title: "Update Failed" }));
});

test("accounts that sign in with Google have no password form", async () => {
  mockApi(api, { "GET /users/7/profile": { ...profile, hasPassword: false } });
  renderPage(<SettingsPage />);
  await openTab("Security");

  expect(screen.getByText("Google-linked account")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Update Password" })).not.toBeInTheDocument();
});

test("the theme buttons switch the theme and save it to the account", async () => {
  mockApi(api, { "GET /users/7/profile": profile, "PUT /users/7/profile": {} });
  renderPage(<SettingsPage />);
  await openTab("Preferences");

  userEvent.click(screen.getByRole("button", { name: "Dark Mode" }));
  expect(document.documentElement).toHaveClass("dark");
  expect(localStorage.getItem("intellecta_theme")).toBe("dark");

  userEvent.click(screen.getByRole("button", { name: "Light Mode" }));
  expect(document.documentElement).not.toHaveClass("dark");
  expect(localStorage.getItem("intellecta_theme")).toBe("light");

  userEvent.click(screen.getByRole("button", { name: "Playful Mode" }));
  expect(document.documentElement).toHaveClass("playful");
  expect(screen.getByRole("button", { name: "Playful Mode" })).toHaveAttribute("aria-pressed", "true");
  expect(screen.getByRole("button", { name: "Light Mode" })).toHaveAttribute("aria-pressed", "false");
  expect(api.put.mock.calls).toEqual(["dark", "light", "playful"].map((theme) => ["/users/7/profile", { theme }]));
});

test("says so when the theme could not be saved to the account", async () => {
  mockApi(api, { "GET /users/7/profile": profile, "PUT /users/7/profile": httpError(500) });
  renderPage(<SettingsPage />);
  await openTab("Preferences");
  userEvent.click(screen.getByRole("button", { name: "Playful Mode" }));

  expect(await screen.findByText(/could not be saved to your account/)).toBeInTheDocument();
  expect(document.documentElement).toHaveClass("playful");
});

test("uploading a picture registers its new address", async () => {
  jest.spyOn(global, "fetch").mockResolvedValue({ ok: true });
  mockApi(api, {
    "GET /users/7/profile": profile,
    "POST /uploadthing/presign": [{ presignedUrl: "https://upload.test/put", fileUrl: "https://files.test/new.png" }],
    "POST /users/7/avatar": (body) => body,
  });
  const { container } = renderPage(<SettingsPage />);
  await screen.findByDisplayValue("Sara");

  userEvent.upload(container.querySelector('input[type="file"]'), new File(["x"], "me.png", { type: "image/png" }));

  await waitFor(() => expect(api.post).toHaveBeenCalledWith("/users/7/avatar", { avatarUrl: "https://files.test/new.png" }));
  expect(await screen.findByRole("button", { name: "Changes Saved" })).toBeInTheDocument();
  expect(screen.getAllByRole("img").map((img) => img.getAttribute("src"))).toContain("https://files.test/new.png");
});

test("says so when the profile cannot be loaded", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /users/7/profile": new Error("offline") });
  renderPage(<SettingsPage />);

  expect(await screen.findByText("Failed to load profile data.")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Settings" })).toBeInTheDocument();
});

test("the study buddy can be minimized or turned off, and the choice is saved", async () => {
  mockApi(api, { "GET /users/7/profile": { ...profile, mascot: "mini" }, "PUT /users/7/profile": {} });
  renderPage(<SettingsPage />);
  await openTab("Preferences");
  expect(screen.getByRole("button", { name: "Minimized" })).toHaveAttribute("aria-pressed", "true");

  userEvent.click(screen.getByRole("button", { name: "Off" }));

  expect(screen.getByRole("button", { name: "Off" })).toHaveAttribute("aria-pressed", "true");
  expect(api.put).toHaveBeenCalledWith("/users/7/profile", { mascot: "off" });
});

test("says so when the study buddy choice could not be saved", async () => {
  mockApi(api, { "GET /users/7/profile": profile, "PUT /users/7/profile": httpError(500) });
  renderPage(<SettingsPage />);
  await openTab("Preferences");

  userEvent.click(screen.getByRole("button", { name: "Off" }));

  expect(await screen.findByText(/could not be saved to your account/)).toBeInTheDocument();
});
