import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Link } from "react-router-dom";
import Mascot from "./Mascot";
import api from "../../services/api";
import { saveMascotMode } from "../../utils/mascotMode";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const facts = {
  mode: "on", name: "Sara", streakDays: 4, studiedToday: false, level: 2, xpToNextLevel: 40, reviewsDue: 2,
  nextExam: { name: "Physics Midterm", daysLeft: 2, topics: 4, topicsLeft: 3 }, weakestSubject: null,
};
const mascot = () => screen.queryByRole("button", { name: /your study buddy. Ask for a tip/ });
const bubble = () => screen.getByRole("status");
// eslint-disable-next-line testing-library/no-node-access -- the drawing is decorative, so it has no role
const mood = () => mascot().querySelector("svg").dataset.mood;

const open = (route = "/notes", props = {}) =>
  renderPage(<><Link to="/quiz">quiz</Link><Mascot {...props} /></>, { route });
const appear = async () => { await act(async () => {}); expect(mascot()).toBeInTheDocument(); };
const pass = (ms) => act(() => { jest.advanceTimersByTime(ms); });

beforeEach(() => {
  jest.useFakeTimers();
  sessionStorage.clear();
  logInAs("STUDENT");
  mockApi(api, { "GET /mascot": facts, "PUT /users/7/profile": {} });
});
afterEach(() => jest.useRealTimers());

test("tells the most urgent thing once per visit, then goes quiet", async () => {
  const { unmount } = open();
  await appear();
  expect(bubble()).toBeEmptyDOMElement();

  pass(1500);
  expect(bubble()).toHaveTextContent("Physics Midterm");
  expect(mood()).toBe("concerned");
  pass(10000);
  expect(bubble()).toBeEmptyDOMElement();
  unmount();

  open();
  await appear();
  pass(5000);
  expect(bubble()).toBeEmptyDOMElement();
});

test("each click tells something else, with a way to act on it", async () => {
  open();
  await appear();

  userEvent.click(mascot());
  expect(bubble()).toHaveTextContent("Physics Midterm");
  userEvent.click(mascot());
  expect(bubble()).toHaveTextContent(/streak|4 days/);
  userEvent.click(mascot());
  expect(bubble()).toHaveTextContent(/2 (reviews|items)/);
  expect(screen.getByRole("button", { name: "Review now" })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Close" }));
  expect(bubble()).toBeEmptyDOMElement();
});

test("hovering makes it happy and keeps the bubble open", async () => {
  open();
  await appear();
  expect(mood()).toBe("idle");
  userEvent.hover(mascot());
  expect(mood()).toBe("happy");

  userEvent.click(mascot());
  pass(30000);
  expect(bubble()).not.toBeEmptyDOMElement();
  userEvent.unhover(mascot());
  pass(10000);
  expect(bubble()).toBeEmptyDOMElement();
  expect(mood()).toBe("idle");
});

test("hides while the page scrolls and comes back afterwards", async () => {
  open();
  await appear();
  userEvent.click(mascot());

  fireEvent.scroll(window);
  expect(bubble()).toBeEmptyDOMElement();
  expect(mascot()).toHaveAttribute("data-pose", "hidden");
  pass(400);
  expect(mascot()).toHaveAttribute("data-pose", "standing");
});

test("can be minimized, brought back and turned off, and each choice is saved", async () => {
  open();
  await appear();
  userEvent.click(mascot());

  userEvent.click(screen.getByRole("button", { name: "Minimize" }));
  expect(mascot()).not.toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: /Bring back/ }));
  expect(bubble()).not.toBeEmptyDOMElement();

  userEvent.click(screen.getByRole("button", { name: "Turn off" }));
  expect(screen.queryByRole("button")).not.toBeInTheDocument();
  expect(api.put.mock.calls.map(([, body]) => body.mascot)).toEqual(["mini", "on", "off"]);

  // Settings brings it back.
  await act(() => saveMascotMode("on"));
  expect(mascot()).toBeInTheDocument();
});

test.each(["off", "mini"])("stays %s for a user who chose that", async (mode) => {
  mockApi(api, { "GET /mascot": { ...facts, mode } });
  open();
  await act(async () => {});
  pass(5000);
  expect(mascot()).not.toBeInTheDocument();
  expect(screen.queryAllByRole("button")).toHaveLength(mode === "mini" ? 1 : 0);
});

test("is absent during a quiz and does not speak up on the timer page", async () => {
  const quiz = open("/AttemptQuiz");
  await act(async () => {});
  expect(mascot()).not.toBeInTheDocument();
  quiz.unmount();

  open("/focus");
  await appear();
  pass(20000);
  expect(bubble()).toBeEmptyDOMElement();
});

test("waits with its greeting until a celebration is over", async () => {
  open("/notes", { busy: true });
  await appear();
  pass(5000);
  expect(bubble()).toBeEmptyDOMElement();
});

test("cheers for new XP", async () => {
  open("/notes", { gain: { xpGained: 50 } });
  await appear();
  expect(bubble()).toHaveTextContent("50 XP");
  expect(mood()).toBe("cheering");
});

test("stays away when its data cannot be loaded, and tries again on the next page", async () => {
  mockApi(api, { "GET /mascot": httpError(500) });
  open();
  await act(async () => {});
  expect(mascot()).not.toBeInTheDocument();

  mockApi(api, { "GET /mascot": facts });
  userEvent.click(screen.getByText("quiz"));
  jest.useRealTimers();
  await waitFor(() => expect(mascot()).toBeInTheDocument());
});
