import api from "./api";
import { browserTimeZone } from "../utils/timeZone";

// A sync reads every class from Google, which can take longer than the default timeout.
const SYNC_TIMEOUT_MS = 90000;

export const getClassroomStatus = () => api.get("/classroom/status");

export const startClassroomConnect = () => api.post("/classroom/connect");

export const finishClassroomConnect = (code, state) =>
  api.post("/classroom/callback", { code, state });

export const syncClassroom = () =>
  api.post(
    "/classroom/sync",
    { timeZone: browserTimeZone() },
    { timeout: SYNC_TIMEOUT_MS }
  );

export const disconnectClassroom = () => api.delete("/classroom");
