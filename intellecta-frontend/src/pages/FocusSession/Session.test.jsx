/* eslint-disable testing-library/no-node-access -- the page has controls with no label or role */
import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import StudySessionDashboard from "./Session";
import api from "../../services/api";
import { onProgress } from "../../utils/celebrations";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ __esModule: true, default: { fire: jest.fn() } }));

const pastSession = {
  id: 1,
  subject: "Chemistry",
  startTime: "2026-01-05T10:00:00Z",
  durationMinutes: 25,
  pomodorosCompleted: 1,
  deepWork: true,
};

function routes(overrides = {}) {
  return {
    "GET /dashboard/user/7": { level: 2, currentXp: 100, nextLevelXp: 400, streakDays: 5, todayStudyHours: 1.5, focusWeek: [] },
    "GET /subjects/user/7": [{ id: 1, name: "Physics" }],
    "GET /courses/user/7": [{ id: 4, courseName: "Linear Algebra" }],
    "GET /sessions/user/7": [pastSession],
    "POST /sessions/user/7/start": { id: 55 },
    "PATCH /sessions/55/end": { newBadges: [] },
    "POST /distractions/user/7": {},
    ...overrides,
  };
}

// These buttons only hold an icon.
const iconButton = (icon) => document.querySelector(`main button .lucide-${icon}`).closest("button");

const loaded = () => screen.findByText("Chemistry:");

async function startSession() {
  await loaded();
  userEvent.click(iconButton("play"));
  await screen.findByText("Work Session Active");
}

// One second at a time, because the timer schedules each tick after a render.
function passSeconds(count) {
  for (let i = 0; i < count; i++) act(() => { jest.advanceTimersByTime(1000); });
}

beforeEach(() => {
  logInAs("STUDENT");
  Swal.fire.mockResolvedValue({ isConfirmed: true });
});

afterEach(() => jest.useRealTimers());

test("shows progress, past sessions and the first subject ready to start", async () => {
  mockApi(api, routes());
  renderPage(<StudySessionDashboard />);

  await loaded();
  expect(screen.getByText("5 Days")).toBeInTheDocument();
  expect(screen.getByText("1.5h")).toBeInTheDocument();
  expect(screen.getByText("Progress to Level 3")).toBeInTheDocument();
  expect(screen.getByText(/^300/)).toBeInTheDocument();
  expect(screen.getByText("+50 XP")).toBeInTheDocument();
  expect(screen.getByText("25:00")).toBeInTheDocument();
  expect(screen.getAllByText("Physics").length).toBeGreaterThan(0);
});

test("starts a session for the chosen subject and counts down", async () => {
  jest.useFakeTimers();
  mockApi(api, routes());
  renderPage(<StudySessionDashboard />);
  await loaded();

  // The subject is printed on the timer and, last, on the closed dropdown.
  userEvent.click(screen.getAllByText("Physics").pop());
  userEvent.click(screen.getByText("Linear Algebra"));
  await startSession();
  passSeconds(3);

  expect(screen.getByText("24:57")).toBeInTheDocument();
  // No start time: the server's clock decides, because this one can be wrong.
  expect(api.post).toHaveBeenCalledWith("/sessions/user/7/start", { subject: "Linear Algebra", deepWork: false });
});

test("a finished work period counts a pomodoro and starts the break", async () => {
  jest.useFakeTimers();
  jest.spyOn(console, "error").mockImplementation(() => {}); // jsdom has no AudioContext for the beep
  mockApi(api, routes());
  renderPage(<StudySessionDashboard />);
  await loaded();

  // Spin buttons in page order: work duration, break duration.
  userEvent.type(screen.getAllByRole("spinbutton")[0], "{selectall}1");
  expect(screen.getByText("01:00")).toBeInTheDocument();
  await startSession();
  passSeconds(60);

  expect(screen.getByText("Break Session Active")).toBeInTheDocument();
  expect(screen.getByText("05:00")).toBeInTheDocument();
  expect(screen.getByText("1 Pomodoro")).toBeInTheDocument();
});

test("pausing asks for the distraction, logs it and resumes", async () => {
  mockApi(api, routes());
  renderPage(<StudySessionDashboard />);
  await startSession();

  userEvent.click(iconButton("pause"));
  expect(screen.getByText("Work Session Paused")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Social Media" }));
  userEvent.click(screen.getByRole("button", { name: "Log Distraction & Resume" }));

  expect(await screen.findByText("Work Session Active")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/distractions/user/7", { reason: "Social Media", duration: "1 min" });
  // Resuming continues the same session.
  expect(api.post.mock.calls.filter(([url]) => url.endsWith("/start"))).toHaveLength(1);
});

test("stopping ends the session, shows the summary and resets the timer", async () => {
  mockApi(api, routes());
  renderPage(<StudySessionDashboard />);
  await startSession();

  userEvent.click(iconButton("square"));

  expect(await screen.findByRole("heading", { name: "Session Complete!" })).toBeInTheDocument();
  expect(screen.getByText("Great work on your Physics session.")).toBeInTheDocument();
  expect(api.patch).toHaveBeenCalledWith("/sessions/55/end", { pomodorosCompleted: 0 });
  expect(screen.getByText("Work Session Paused")).toBeInTheDocument();
  expect(screen.getByText("25:00")).toBeInTheDocument();
});

test("the summary shows the XP really earned and the new badges, and the streak goes up", async () => {
  let currentXp = 100, streakDays = 5;
  mockApi(api, routes({
    "GET /dashboard/user/7": () => ({ level: 2, currentXp, streakDays, nextLevelXp: 400 }),
    "PATCH /sessions/55/end": () => { currentXp = 124; streakDays = 6; return { newBadges: [{ displayName: "Night Owl" }] }; },
  }));
  renderPage(<StudySessionDashboard />);
  await startSession();

  userEvent.click(iconButton("square"));

  expect(await screen.findByText("+24")).toBeInTheDocument();
  expect(screen.getByText("Night Owl")).toBeInTheDocument();
  expect(screen.getByText("6 Days")).toBeInTheDocument();
});

test("celebrations wait until the summary is closed", async () => {
  const announced = [];
  const stop = onProgress(({ onNextPage }) => announced.push(onNextPage));
  mockApi(api, routes());
  renderPage(<StudySessionDashboard />);
  await startSession();

  userEvent.click(iconButton("square"));
  await screen.findByRole("heading", { name: "Session Complete!" });
  expect(announced).toEqual([true]);

  userEvent.click(screen.getByRole("button", { name: "Back to Dashboard" }));
  expect(announced).toEqual([true, false]);
  expect(screen.queryByRole("heading", { name: "Session Complete!" })).not.toBeInTheDocument();
  stop();
});

test("the session keeps running when the stop is not confirmed", async () => {
  Swal.fire.mockResolvedValue({ isConfirmed: false });
  mockApi(api, routes());
  renderPage(<StudySessionDashboard />);
  await startSession();

  userEvent.click(iconButton("square"));

  await waitFor(() => expect(Swal.fire).toHaveBeenCalled());
  expect(screen.getByText("Work Session Active")).toBeInTheDocument();
  expect(api.patch).not.toHaveBeenCalled();
});

test("a new student sees empty states", async () => {
  mockApi(api, routes({ "GET /subjects/user/7": [], "GET /courses/user/7": [], "GET /sessions/user/7": [] }));
  renderPage(<StudySessionDashboard />);

  expect(await screen.findByText("5 Days")).toBeInTheDocument();
  expect(screen.getByText("No recent sessions found.")).toBeInTheDocument();
  expect(screen.getByText("Select Subject")).toBeInTheDocument();
});

test("one failed request does not hide the rest, and a failed start leaves the timer stopped", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({
    "GET /dashboard/user/7": new Error("offline"),
    "POST /sessions/user/7/start": new Error("offline"),
  }));
  renderPage(<StudySessionDashboard />);
  await loaded();

  userEvent.click(iconButton("play"));

  await waitFor(() => expect(console.error).toHaveBeenCalled());
  expect(screen.getByText("Work Session Paused")).toBeInTheDocument();
  expect(screen.getByText("25:00")).toBeInTheDocument();
});
