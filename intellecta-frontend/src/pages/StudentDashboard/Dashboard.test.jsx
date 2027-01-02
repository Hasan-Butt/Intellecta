import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import DashboardPage from "./Dashboard";
import api from "../../services/api";
import { onProgress } from "../../utils/celebrations";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const dashboard = {
  username: "Sara",
  streakDays: 4,
  dailyGoalPct: 50,
  todayStudyHours: 3,
  dailyGoalHours: 6,
  level: 2,
  levelTitle: "Explorer",
  currentXp: 1250,
  nextLevelXp: 2000,
  xpProgressPct: 40,
  totalSessions: 9,
  focusWeek: [{ dayLabel: "Mon", focusMinutes: 60, hadDistraction: false }],
  reviewQueue: [{ id: 1, title: "Laplace transforms", subtitle: "Maths" }],
  todaySchedule: [{ subject: "Linear Algebra", topic: "Exam in 2 days", badge: "Urgent" }],
  distractionSummary: { mostRecentReason: "Doorbell", mostRecentTimeAgo: "5m ago", dailyCounts: [0, 0, 0, 0, 0, 0, 1] },
  leaderboard: [
    { userId: 3, rank: 1, username: "Omar", focusHours: 20 },
    { userId: 7, rank: 2, username: "Sara", focusHours: 12, currentUser: true },
  ],
};

const savedChecklist = () => JSON.parse(localStorage.getItem("preExamChecklist"));

beforeEach(() => logInAs("STUDENT"));

test("shows the student's progress, review queue, schedule and standing", async () => {
  mockApi(api, { "GET /dashboard/user/7": dashboard });
  renderPage(<DashboardPage />);

  expect(await screen.findByRole("heading", { name: "Welcome back, Sara!" })).toBeInTheDocument();
  expect(screen.getByText(/You have completed 9 sessions and/)).toBeInTheDocument();
  expect(screen.getByText("4 Days")).toBeInTheDocument();
  expect(screen.getByText("1,250 XP")).toBeInTheDocument();
  expect(screen.getByText("Laplace transforms")).toBeInTheDocument();
  expect(screen.getByText("Linear Algebra")).toBeInTheDocument();
  expect(screen.getByText("Exam in 2 days")).toBeInTheDocument();
  expect(screen.getByText("Doorbell")).toBeInTheDocument();
  expect(screen.getByText("Sara (You)")).toBeInTheDocument();
  expect(screen.getByText("Omar")).toBeInTheDocument();
});

test("shows the new level and streak when XP is earned in another tab", async () => {
  let data = { ...dashboard, level: 2, streakDays: 4 };
  mockApi(api, { "GET /dashboard/user/7": () => data });
  renderPage(<DashboardPage />);
  await screen.findByTestId("distraction-days");

  data = { ...data, level: 3, streakDays: 5 };
  act(() => { window.dispatchEvent(new StorageEvent("storage", { key: "intellecta_progress_changed" })); });

  await waitFor(() => expect(document.body).toHaveTextContent(/Level 3|Lv\.? ?3/));
});

test("the distraction chart ends with today", async () => {
  mockApi(api, { "GET /dashboard/user/7": dashboard });
  renderPage(<DashboardPage />);

  const letters = (await screen.findByTestId("distraction-days")).textContent;
  const week = "SMTWTFSSMTWTFS";
  expect(letters).toBe(week.slice(new Date().getDay() + 1, new Date().getDay() + 8));
});

test("logging a distraction saves it and refreshes the summary", async () => {
  let recent = "None logged";
  mockApi(api, {
    "GET /dashboard/user/7": () => ({ ...dashboard, distractionSummary: { mostRecentReason: recent } }),
    "POST /distractions/user/7": (body) => { recent = body.reason; return {}; },
  });
  renderPage(<DashboardPage />);
  const input = await screen.findByPlaceholderText("What broke your focus?");

  userEvent.type(input, "Loud neighbours");
  userEvent.click(screen.getByRole("button", { name: "Log Distraction" }));

  expect(await screen.findByText("Loud neighbours")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/distractions/user/7", { reason: "Loud neighbours" });
  expect(input).toHaveValue("");
});

test("adding a review item creates a flagged note and shows it in the queue", async () => {
  const reviewQueue = [];
  mockApi(api, {
    "GET /dashboard/user/7": () => ({ ...dashboard, reviewQueue: [...reviewQueue] }),
    "POST /notes/user/7": (body) => { reviewQueue.push({ id: 2, title: body.title }); return { id: 2 }; },
  });
  renderPage(<DashboardPage />);

  expect(await screen.findByText("Nothing is due for review")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Add Item" }));
  const submit = screen.getByRole("button", { name: "Add to Review Queue" });
  expect(submit).toBeDisabled();
  userEvent.type(screen.getByPlaceholderText(/Laplace Transforms/), "Eigenvalues");
  userEvent.type(screen.getByPlaceholderText(/Write the key points/), "det(A - xI) = 0");
  userEvent.click(submit);

  expect(await screen.findByText("Eigenvalues")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/notes/user/7", {
    title: "Eigenvalues",
    content: "det(A - xI) = 0",
    flaggedForReview: true,
  });
  await waitFor(() => expect(screen.queryByText("Flag Item for Review")).not.toBeInTheDocument());
});

test("changing the daily goal saves the new number of hours", async () => {
  let dailyGoalHours = 6;
  mockApi(api, {
    "GET /dashboard/user/7": () => ({ ...dashboard, dailyGoalHours }),
    "PATCH /dashboard/user/7/goal": (body, url) => { dailyGoalHours = Number(url.split("hours=")[1]); return {}; },
  });
  renderPage(<DashboardPage />);

  userEvent.click(await screen.findByText(/^Daily Goal/));
  userEvent.click(screen.getByRole("button", { name: "+" }));
  userEvent.click(screen.getByRole("button", { name: "Set as Daily Goal" }));

  expect(await screen.findByText(/3 \/ 6\.5/)).toBeInTheDocument();
  expect(api.patch).toHaveBeenCalledWith("/dashboard/user/7/goal?hours=6.5");
  expect(screen.queryByText("Update Daily Study Goal")).not.toBeInTheDocument();
});

test("checklist items can be added and deleted, and are remembered", async () => {
  mockApi(api, { "GET /dashboard/user/7": dashboard });
  renderPage(<DashboardPage />);
  expect(await screen.findByText("Pack student ID")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Add" }));
  userEvent.type(screen.getByPlaceholderText("e.g. Know exam room/location"), "Charge calculator");
  userEvent.selectOptions(screen.getByRole("combobox"), "Required Documents");
  // The review queue has its own "Add Item" button; the dialog's comes last.
  userEvent.click(screen.getAllByRole("button", { name: "Add Item" }).pop());

  expect(screen.getByText("Charge calculator")).toBeInTheDocument();
  expect(savedChecklist()).toContainEqual(
    expect.objectContaining({ label: "Charge calculator", category: "Required Documents", done: false })
  );

  // Defaults come first, in order: location, student ID, sleep.
  userEvent.click(screen.getAllByTitle("Delete checklist item")[1]);
  userEvent.click(screen.getByRole("button", { name: "Delete" }));

  expect(screen.queryByText("Pack student ID")).not.toBeInTheDocument();
  expect(savedChecklist().map((item) => item.label)).not.toContain("Pack student ID");
});

test("a new student sees the empty states", async () => {
  mockApi(api, { "GET /dashboard/user/7": { username: "Sara" } });
  renderPage(<DashboardPage />);

  expect(await screen.findByText("Nothing is due for review")).toBeInTheDocument();
  expect(screen.getByText(/No upcoming exams/)).toBeInTheDocument();
  expect(screen.getByText("None logged")).toBeInTheDocument();
});

test("still opens with default values when the dashboard request fails", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /dashboard/user/7": new Error("offline") });
  renderPage(<DashboardPage />);

  expect(await screen.findByRole("heading", { name: "Welcome back, Student!" })).toBeInTheDocument();
  expect(screen.getByText("Pack student ID")).toBeInTheDocument();
});

test("a badge awarded while the page loads can be celebrated right away", async () => {
  const announced = jest.fn();
  const stop = onProgress(announced);
  mockApi(api, { "GET /dashboard/user/7": dashboard });
  renderPage(<DashboardPage />);

  await screen.findByRole("heading", { name: "Welcome back, Sara!" });
  expect(announced).toHaveBeenCalledTimes(1);
  stop();
});
