import api from "../services/api";
import { unsubscribeFromPush } from "./pwa";
import { clearAuthData, getRole, getToken, getUserId, logout, setAuthData } from "./auth";

jest.mock("../services/api");
jest.mock("./pwa", () => ({ unsubscribeFromPush: jest.fn() }));

const { location } = window;

beforeEach(() => {
  delete window.location;
  window.location = { href: "/notes" };
  unsubscribeFromPush.mockResolvedValue();
});

afterEach(() => { window.location = location; });

test("stores and returns the signed-in user", () => {
  setAuthData("7", "STUDENT", "abc");

  expect([getUserId(), getRole(), getToken()]).toEqual(["7", "STUDENT", "abc"]);
});

test("leaves out values that are not given, so a refresh keeps the token", () => {
  setAuthData("7", "STUDENT", "abc");
  setAuthData("7", "ADMIN");

  expect(getRole()).toBe("ADMIN");
  expect(getToken()).toBe("abc");
});

test("clearing removes only the sign-in data", () => {
  localStorage.setItem("intellecta_theme", "dark");
  setAuthData("7", "STUDENT", "abc");

  clearAuthData();

  expect([getUserId(), getRole(), getToken()]).toEqual([null, null, null]);
  expect(localStorage.getItem("intellecta_theme")).toBe("dark");
});

test("logout tells the server before dropping the token, then opens the login page", async () => {
  setAuthData("7", "STUDENT", "abc");
  let tokenDuringRequest;
  api.post.mockImplementation(() => { tokenDuringRequest = getToken(); return Promise.resolve({}); });

  await logout();

  expect(api.post).toHaveBeenCalledWith("/auth/logout");
  expect(tokenDuringRequest).toBe("abc");
  expect(getToken()).toBeNull();
  expect(window.location.href).toBe("/login");
});

test("logout stops reminders on this device, and works even when that fails", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  unsubscribeFromPush.mockRejectedValue(new Error("push service unreachable"));
  setAuthData("7", "STUDENT", "abc");
  api.post.mockResolvedValue({});

  await logout();

  expect(unsubscribeFromPush).toHaveBeenCalledTimes(1);
  expect(getToken()).toBeNull();
  expect(window.location.href).toBe("/login");
});

test("logout still signs out locally when the server cannot be reached", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  setAuthData("7", "STUDENT", "abc");
  api.post.mockRejectedValue(new Error("offline"));

  await logout();

  expect(getUserId()).toBeNull();
  expect(window.location.href).toBe("/login");
});
