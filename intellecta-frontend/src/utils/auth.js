import api from "../services/api";
import { unsubscribeFromPush } from "./pwa";

const USER_ID_KEY = "intellecta_userId";
const ROLE_KEY = "intellecta_role";
const TOKEN_KEY = "intellecta_token";

export function setAuthData(userId, role, token) {
  if (userId) localStorage.setItem(USER_ID_KEY, userId);
  if (role) localStorage.setItem(ROLE_KEY, role);
  if (token) localStorage.setItem(TOKEN_KEY, token);
}

export function getUserId() {
  return localStorage.getItem(USER_ID_KEY);
}

export function getRole() {
  return localStorage.getItem(ROLE_KEY);
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function clearAuthData() {
  localStorage.removeItem(USER_ID_KEY);
  localStorage.removeItem(ROLE_KEY);
  localStorage.removeItem(TOKEN_KEY);
}

/** For the logout buttons. */
export async function logout() {
  // The next person to use this browser must not get this student's reminders. The server
  // forgets the device when its next reminder cannot be delivered.
  await unsubscribeFromPush().catch((e) => console.error("Could not turn off reminders:", e));
  await endSession();
}

/** For a session that expired or could not be checked. The student did not ask to leave, so reminders stay on. */
export async function endSession() {
  try {
    await api.post("/auth/logout");
  } catch (e) {
    console.error("Logout request failed:", e);
  } finally {
    clearAuthData();
    window.location.href = "/login";
  }
}
