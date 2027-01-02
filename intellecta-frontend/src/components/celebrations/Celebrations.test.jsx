import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Link, Route, Routes } from "react-router-dom";
import { useReducedMotion } from "framer-motion";
import Celebrations from "./Celebrations";
import api from "../../services/api";
import { announceProgress } from "../../utils/celebrations";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("framer-motion", () => ({ ...jest.requireActual("framer-motion"), useReducedMotion: jest.fn() }));

const CLAIM = "POST /users/7/celebrations/claim";
const nothing = { xpGained: 0, xp: 120, level: 1, events: [] };
const streak = (streakDays) => ({ type: "STREAK", streakDays });
const levelUp = { type: "LEVEL_UP", level: 4, levelTitle: "Apprentice" };
const badge = { type: "BADGE", badge: { displayName: "Night Owl", description: "Studied late", rarity: "EPIC" } };

/** Like the server: each answer is handed out once, then there is nothing left. */
const claims = (...answers) => ({ [CLAIM]: () => answers.shift() ?? nothing });
const claimCount = () => api.post.mock.calls.filter(([url]) => url.endsWith("/claim")).length;

const Page = ({ name }) => (
  <>
    <p>{name} page</p>
    <Link to="/notes">notes</Link>
    <Link to="/AttemptQuiz">quiz</Link>
  </>
);

const open = (route = "/home") =>
  renderPage(
    <Routes>
      <Route element={<Celebrations />}>
        <Route path="/home" element={<Page name="Home" />} />
        <Route path="/notes" element={<Page name="Notes" />} />
        <Route path="/AttemptQuiz" element={<Page name="Quiz" />} />
      </Route>
    </Routes>,
    { route }
  );

beforeEach(() => logInAs("STUDENT"));
afterEach(() => jest.useRealTimers());

test("nothing new means nothing is shown", async () => {
  mockApi(api, claims());
  open();

  await waitFor(() => expect(claimCount()).toBe(1));
  expect(screen.getByText("Home page")).toBeInTheDocument();
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  expect(screen.queryByRole("status")).not.toBeInTheDocument();
});

test("streak, level up and badge play one after the other, then the page is free again", async () => {
  mockApi(api, claims({ ...nothing, events: [streak(4), levelUp, badge] }));
  open();

  expect(await screen.findByRole("dialog", { name: "4-day streak!" })).toHaveTextContent("You studied 4 days in a row.");
  expect(screen.getByLabelText("Studied on the last 4 of 7 days")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Next" }));

  expect(screen.getByRole("dialog", { name: "Level up!" })).toHaveTextContent("You reached level 4.");
  expect(screen.getByText("Apprentice")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Next" }));

  expect(screen.getByRole("dialog", { name: "Night Owl" })).toHaveTextContent("Badge unlocked");
  expect(screen.getByText("EPIC")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Continue" }));

  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test.each([
  [1, "Streak started!", "Study again tomorrow"],
  [7, "7-day streak!", "A full week without a gap."],
  [21, "21-day streak!", "3 full weeks"],
])("a %i-day streak has its own words", async (days, title, words) => {
  mockApi(api, claims({ ...nothing, events: [streak(days)] }));
  open();

  expect(await screen.findByRole("dialog", { name: title })).toHaveTextContent(words);
});

test("everything can be skipped at once", async () => {
  mockApi(api, claims({ ...nothing, events: [streak(2), levelUp, badge] }));
  open();
  await screen.findByRole("dialog");

  userEvent.click(screen.getByRole("button", { name: "Skip all (3)" }));

  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test("Escape and a click outside skip the current one", async () => {
  mockApi(api, claims({ ...nothing, events: [streak(2), levelUp] }));
  open();
  await screen.findByRole("dialog", { name: "2-day streak!" });

  fireEvent.keyDown(screen.getByRole("button", { name: "Next" }), { key: "Escape" });
  expect(screen.getByRole("dialog", { name: "Level up!" })).toBeInTheDocument();

  userEvent.click(screen.getByTestId("celebration-backdrop"));
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test("the keyboard stays inside while it is open and returns to the page afterwards", async () => {
  mockApi(api, claims(nothing, { ...nothing, events: [streak(2), levelUp] }));
  open();
  await waitFor(() => expect(claimCount()).toBe(1));
  screen.getByText("notes").focus();
  act(() => announceProgress());

  const next = await screen.findByRole("button", { name: "Next" });
  expect(next).toHaveFocus();
  fireEvent.keyDown(next, { key: "Tab" });
  expect(screen.getByRole("button", { name: "Skip all (2)" })).toHaveFocus();
  fireEvent.keyDown(document.activeElement, { key: "Tab" });
  expect(next).toHaveFocus();

  userEvent.click(screen.getByRole("button", { name: "Skip all (2)" }));
  expect(screen.getByText("notes")).toHaveFocus();
});

test("an XP gain shows a small note that refreshes the sidebar and goes away", async () => {
  jest.useFakeTimers();
  const refreshed = jest.fn();
  window.addEventListener("userDataUpdated", refreshed);
  mockApi(api, claims({ xpGained: 50, xp: 300, level: 2, events: [] }));
  open();
  await act(async () => {});

  expect(screen.getByRole("status")).toHaveTextContent("+50 XP");
  expect(screen.getByRole("status")).toHaveTextContent("Level 2");
  expect(refreshed).toHaveBeenCalledTimes(1);

  act(() => { jest.advanceTimersByTime(5000); });
  jest.useRealTimers();
  await waitFor(() => expect(screen.queryByRole("status")).not.toBeInTheDocument());
  window.removeEventListener("userDataUpdated", refreshed);
});

test("the XP note waits until the celebrations are closed", async () => {
  mockApi(api, claims({ xpGained: 50, xp: 300, level: 2, events: [streak(2)] }));
  open();
  await screen.findByRole("dialog");
  expect(screen.queryByRole("status")).not.toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Continue" }));
  expect(screen.getByRole("status")).toHaveTextContent("+50 XP");
});

test("the server is asked once, not on every page", async () => {
  mockApi(api, claims());
  open();
  await waitFor(() => expect(claimCount()).toBe(1));

  userEvent.click(screen.getByText("notes"));

  expect(screen.getByText("Notes page")).toBeInTheDocument();
  expect(claimCount()).toBe(1);
});

test("new progress is celebrated at once, or on the next page when asked to wait", async () => {
  mockApi(api, claims(nothing, { ...nothing, events: [streak(3)] }, { ...nothing, events: [levelUp] }));
  open();
  await waitFor(() => expect(claimCount()).toBe(1));

  act(() => announceProgress());
  await screen.findByRole("dialog", { name: "3-day streak!" });
  userEvent.click(screen.getByRole("button", { name: "Continue" }));

  act(() => announceProgress({ onNextPage: true }));
  expect(claimCount()).toBe(2);
  userEvent.click(screen.getByText("notes"));
  expect(await screen.findByRole("dialog", { name: "Level up!" })).toBeInTheDocument();
});

test("progress announced while the server is still answering is not lost", async () => {
  mockApi(api, claims(nothing, { ...nothing, events: [streak(3)] }));
  open();
  act(() => announceProgress());

  expect(await screen.findByRole("dialog", { name: "3-day streak!" })).toBeInTheDocument();
  expect(claimCount()).toBe(2);
});

test("nothing covers a running quiz", async () => {
  mockApi(api, claims({ ...nothing, events: [streak(3)] }));
  open("/AttemptQuiz");
  act(() => announceProgress());
  expect(claimCount()).toBe(0);

  userEvent.click(screen.getByText("notes"));
  expect(await screen.findByRole("dialog", { name: "3-day streak!" })).toBeInTheDocument();
});

test("a failed request is silent and tried again on the next page", async () => {
  mockApi(api, { [CLAIM]: httpError(500) });
  open();
  await waitFor(() => expect(claimCount()).toBe(1));
  await act(async () => {});
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();

  mockApi(api, claims({ ...nothing, events: [streak(3)] }));
  userEvent.click(screen.getByText("notes"));
  expect(await screen.findByRole("dialog", { name: "3-day streak!" })).toBeInTheDocument();
});

test("reduced motion keeps the message and drops the confetti", async () => {
  mockApi(api, claims({ ...nothing, events: [levelUp] }));
  const { unmount } = open();
  await screen.findByRole("dialog");
  expect(screen.getByTestId("confetti")).toBeInTheDocument();
  unmount();

  useReducedMotion.mockReturnValue(true);
  mockApi(api, claims({ ...nothing, events: [levelUp] }));
  open();
  expect(await screen.findByRole("dialog", { name: "Level up!" })).toBeInTheDocument();
  expect(screen.queryByTestId("confetti")).not.toBeInTheDocument();
});

test("a badge whose picture is missing shows a trophy instead", async () => {
  mockApi(api, claims({ ...nothing, events: [{ ...badge, badge: { ...badge.badge, imageUrl: "/gone.png" } }] }));
  open();
  const dialog = await screen.findByRole("dialog");
  // eslint-disable-next-line testing-library/no-node-access -- the picture is decorative, so it has no role
  const picture = () => dialog.querySelector("img");
  fireEvent.error(picture());

  expect(picture()).not.toBeInTheDocument();
  // eslint-disable-next-line testing-library/no-node-access
  expect(dialog.querySelector(".lucide-trophy")).toBeInTheDocument();
});
