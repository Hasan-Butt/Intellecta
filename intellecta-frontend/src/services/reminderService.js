import api from "./api";
import { browserTimeZone } from "../utils/timeZone";

/** Resolves to { publicKey }, which is null while reminders are not set up on the server. */
export const getReminderStatus = () => api.get("/reminders");

/** This device's settings; the body is empty when reminders are off. */
export const findReminderDevice = (endpoint) => api.post("/reminders/device/find", { endpoint });

export function saveReminderDevice(subscription, settings) {
  const { endpoint, keys } = subscription.toJSON();
  return api.put("/reminders/device", {
    endpoint,
    p256dh: keys.p256dh,
    auth: keys.auth,
    timeZone: browserTimeZone(),
    settings,
  });
}

export const removeReminderDevice = (endpoint) => api.post("/reminders/device/remove", { endpoint });
