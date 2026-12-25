import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import PeerComparison from "./peerComparison";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const me = {
  username: "Sara", globalRank: 37, level: 2, focusMinutes: 200, totalNotes: 8, totalPomodoros: 5,
  heatmap: Array(14).fill(4), sectionalXp: { Physics: 100 },
};
const peer = {
  username: "Ali", globalRank: 12, level: 9, focusMinutes: 110, totalNotes: 3, totalPomodoros: 9,
  heatmap: Array(14).fill(1), sectionalXp: { Physics: 50 },
};

const routes = (data = { me, peer }) => ({
  "GET /leaderboards/compare/7/9": data,
  "GET /leaderboards/sectional/categories": ["Physics", null, "Biology"],
});

function renderComparison(query = "?userId=7&peerId=9") {
  return renderPage(
    <Routes>
      <Route path="/peers" element={<PeerComparison />} />
      <Route path="/leaderboard" element={<p>Leaderboard page</p>} />
      <Route path="/schedule" element={<p>Schedule page</p>} />
    </Routes>,
    { route: `/peers${query}` }
  );
}

beforeEach(() => logInAs());

test("compares the two students' rank, level and focus intensity", async () => {
  mockApi(api, routes());
  renderComparison();

  expect(await screen.findByText("Detailed performance breakdown between you and Ali.")).toBeInTheDocument();
  expect(screen.getByText("25")).toBeInTheDocument(); // rank delta
  expect(screen.getByText("7")).toBeInTheDocument(); // level gap
  expect(screen.getByText("100%")).toBeInTheDocument(); // every hour at 4 of 4
  expect(screen.getByText("25%")).toBeInTheDocument(); // every hour at 1 of 4
  expect(screen.getByText("Physics")).toBeInTheDocument();
  expect(screen.getByText("Biology")).toBeInTheDocument();
});

test("praises the student who is ahead", async () => {
  mockApi(api, routes());
  renderComparison();

  expect(await screen.findByRole("heading", { name: "Focus Champion" })).toBeInTheDocument();
  expect(screen.getByText(/You have 1h 30m more focus time than Ali/)).toBeInTheDocument();
  expect(screen.getByText(/You've created 8 notes compared to their 3/)).toBeInTheDocument();
  expect(screen.getByText(/completed 5 Pomodoro sessions, which is 4 fewer than Ali/)).toBeInTheDocument();
});

test("points out the gap to a student who is behind", async () => {
  mockApi(api, routes({ me: { ...me, focusMinutes: 65, totalNotes: 1, totalPomodoros: 12 }, peer }));
  renderComparison();

  expect(await screen.findByRole("heading", { name: "Focus Gap" })).toBeInTheDocument();
  expect(screen.getByText(/Ali has accumulated 45 minutes more focus time/)).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Note Taking Gap" })).toBeInTheDocument();
  expect(screen.getByText(/which is 3 more than Ali/)).toBeInTheDocument();
});

test("equal focus time is a tie", async () => {
  mockApi(api, routes({ me: { ...me, focusMinutes: 110 }, peer }));
  renderComparison();

  expect(await screen.findByRole("heading", { name: "Evenly Matched" })).toBeInTheDocument();
});

test("the report can be printed, and the call to action opens the schedule", async () => {
  const { print } = window;
  window.print = jest.fn();
  mockApi(api, routes());
  renderComparison();

  userEvent.click(await screen.findByRole("button", { name: "Download PDF Report" }));
  expect(window.print).toHaveBeenCalledTimes(1);
  window.print = print;

  userEvent.click(screen.getByRole("button", { name: "Apply Schedule Optimization" }));
  expect(screen.getByText("Schedule page")).toBeInTheDocument();
});

test("without a chosen peer it explains how to pick one", async () => {
  mockApi(api);
  renderComparison("");

  expect(await screen.findByText(/Please select a peer/)).toBeInTheDocument();
  expect(api.get).not.toHaveBeenCalledWith("/leaderboards/sectional/categories");

  userEvent.click(screen.getByRole("button", { name: "Back to Leaderboard" }));
  expect(screen.getByText("Leaderboard page")).toBeInTheDocument();
});

test("a failed comparison says so", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes(httpError(404)));
  renderComparison();

  expect(await screen.findByText("Failed to load peer comparison data.")).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Deep Peer Comparison" })).not.toBeInTheDocument();
});
