import api from "../services/api";

/** The IANA name of this browser's time zone, such as "Asia/Karachi". */
export const browserTimeZone = () => Intl.DateTimeFormat().resolvedOptions().timeZone;

/**
 * Tells the server which time zone this user is in, because it groups study time by the user's own
 * days. `known` is what the server has now; an older server does not send it and is left alone.
 */
export async function reportTimeZone(userId, known) {
  const timeZone = browserTimeZone();
  if (known === undefined || !timeZone || timeZone === known) return;
  try {
    await api.put(`/users/${userId}/profile`, { timeZone });
  } catch (err) {
    console.error("Could not save the time zone:", err);
  }
}
