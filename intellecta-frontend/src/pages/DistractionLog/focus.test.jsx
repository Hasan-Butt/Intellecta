/* eslint-disable testing-library/no-node-access -- the page has controls with no label or role */
import { screen, waitFor } from "@testing-library/react";
import PerformanceDashboard from "./focus";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

// Local date-time without a zone, the way the backend sends it.
function at(days, time) {
  const date = new Date();
  date.setDate(date.getDate() - days);
  const pad = (n) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${time}:00`;
}

const session = (id, subject, days, start, end, durationMinutes, deepWork = false) => ({
  id, subject, durationMinutes, deepWork, startTime: at(days, start), endTime: at(days, end),
});

const sessions = [
  session(1, "Physics", 1, "14:00", "15:30", 90, true),
  session(2, "Chemistry", 2, "09:00", "09:30", 30),
];

const attempt = (topic, score, questions, extra = {}) => ({
  score, graded: true, totalQuestions: questions, quiz: { topic, questions: [] }, ...extra,
});

function routes(overrides = {}) {
  return {
    "GET /sessions/user/7": sessions,
    "GET /quizzes/attempts/user/7": [],
    "GET /distractions/user/7/logs": [],
    ...overrides,
  };
}

// The number printed next to a label, inside the same card.
const near = (label) => screen.getByText(label).parentElement;

beforeEach(() => logInAs("STUDENT"));

test("splits focus time by subject and works out the totals", async () => {
  mockApi(api, routes());
  renderPage(<PerformanceDashboard />);

  expect(await screen.findByText("Physics (75%)")).toBeInTheDocument();
  expect(screen.getByText("Chemistry (25%)")).toBeInTheDocument();
  expect(screen.getByText("2.0h")).toBeInTheDocument();
  expect(screen.getByText("50% Deep Work")).toBeInTheDocument();
  expect(screen.getByText("90m")).toBeInTheDocument();
  expect(near("Avg. Session Duration")).toHaveTextContent("60m");
  expect(near("Focus Hours per Day")).toHaveTextContent("1.0h/day");
});

test("subject shares always add up to 100", async () => {
  const thirds = ["Art", "Biology", "Civics"].map((subject, i) => session(i, subject, 1, "10:00", "10:20", 20));
  mockApi(api, routes({ "GET /sessions/user/7": thirds }));
  renderPage(<PerformanceDashboard />);

  await screen.findByText(/^Art \(/);
  const shares = screen.getAllByText(/^(Art|Biology|Civics) \(\d+%\)$/).map((el) => Number(el.textContent.match(/\d+/)[0]));
  expect(shares).toHaveLength(3);
  expect(shares.reduce((a, b) => a + b, 0)).toBe(100);
});

test("names the two hours with the most deep work as the prime slot", async () => {
  mockApi(api, routes());
  renderPage(<PerformanceDashboard />);

  // Once for the past week, once for all sessions.
  expect(await screen.findAllByText("02:00 PM — 04:00 PM")).toHaveLength(2);
  expect(screen.getByText("Optimal Flow")).toBeInTheDocument();
});

test("a session interrupted by a distraction lowers concentration quality", async () => {
  mockApi(api, routes({ "GET /distractions/user/7/logs": [{ id: 1, loggedAt: at(1, "14:30") }] }));
  renderPage(<PerformanceDashboard />);

  await waitFor(() => expect(near("Deep Work Depth").parentElement).toHaveTextContent("50%"));
});

test("rates topics by graded objective questions only, weakest first", async () => {
  const mixedQuestions = [{ questionType: "OBJECTIVE" }, { questionType: "OBJECTIVE" }, { questionType: "DESCRIPTIVE" }];
  mockApi(api, routes({
    "GET /sessions/user/7": [], // no other percentages on the page
    "GET /quizzes/attempts/user/7": [
      attempt("Optics", 2, 3, { quiz: { topic: "Optics", questions: mixedQuestions } }),
      attempt("Waves", 3, 10),
      attempt("Ungraded topic", 0, 10, { graded: false }),
    ],
  }));
  renderPage(<PerformanceDashboard />);

  expect(await screen.findByText("Concept mastered")).toBeInTheDocument();
  expect(screen.getByText("100%")).toBeInTheDocument();
  expect(screen.getByText("Requires immediate review")).toBeInTheDocument();
  expect(screen.getByText("30%")).toBeInTheDocument();
  expect(screen.queryByText("Ungraded topic")).not.toBeInTheDocument();
  expect(screen.getAllByRole("heading", { level: 4 }).map((h) => h.textContent)).toEqual(["Waves", "Optics"]);
});

test("explains what to do when there is no data", async () => {
  mockApi(api, routes({ "GET /sessions/user/7": [] }));
  renderPage(<PerformanceDashboard />);
  await waitFor(() => expect(api.get).toHaveBeenCalledWith("/distractions/user/7/logs"));

  expect(screen.getByText("Complete a focus session to unlock allocation.")).toBeInTheDocument();
  expect(screen.getByText("Complete a focus session to unlock this audit.")).toBeInTheDocument();
  expect(screen.getByText("No quiz data available yet.")).toBeInTheDocument();
  expect(screen.getByText("No data yet")).toBeInTheDocument();
  expect(screen.queryByText("Optimal Flow")).not.toBeInTheDocument();
});

test("a failed request leaves the other cards working", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({
    "GET /quizzes/attempts/user/7": new Error("offline"),
    "GET /distractions/user/7/logs": new Error("offline"),
  }));
  renderPage(<PerformanceDashboard />);

  expect(await screen.findByText("Physics (75%)")).toBeInTheDocument();
  expect(screen.getByText("No quiz data available yet.")).toBeInTheDocument();
});
