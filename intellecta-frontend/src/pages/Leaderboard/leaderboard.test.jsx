import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes, useLocation } from "react-router-dom";
import Leaderboard from "./leaderboard";
import api from "../../services/api";
import { progressChanged } from "../../utils/celebrations";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const entry = (userId, username, rank, xp, level, extra = {}) => ({ userId, username, rank, xp, level, xpProgressPct: 10, ...extra });
const board = [
  entry(1, "Ali", 1, 900, 4),
  entry(7, "Sara", 2, 600, 3, { currentUser: true }),
  entry(3, "Omar", 3, 300, 2),
  entry(4, "Hina", 4, 100, 1),
];

const routes = (overrides = {}) => ({
  "GET /leaderboards/global/7": board,
  "GET /leaderboards/sectional/categories": ["Physics", "Computer Science"],
  "GET /leaderboards/sectional/7": [entry(3, "Omar", 1, 80, 2, { discipline: "Physics" }), entry(7, "Sara", 2, 50, 3, { currentUser: true })],
  "GET /achievements/user/7/all": [],
  ...overrides,
});

function PeersProbe() {
  return <p>Report {useLocation().search}</p>;
}

function renderLeaderboard() {
  return renderPage(
    <Routes>
      <Route path="/leaderboard" element={<Leaderboard />} />
      <Route path="/peers" element={<PeersProbe />} />
    </Routes>,
    { route: "/leaderboard" }
  );
}

// The switch next to "Anonymous Mode" has no label of its own; it is the page's first unnamed button.
const anonymousSwitch = () => screen.getAllByRole("button", { name: "" })[0];

beforeEach(() => logInAs());

test("ranks everyone and works out the student's own standing", async () => {
  mockApi(api, routes());
  renderLeaderboard();

  const row = await screen.findByRole("row", { name: /Omar/ });
  expect(within(row).getByText("03")).toBeInTheDocument();
  expect(within(row).getByText("300 XP")).toBeInTheDocument();
  expect(screen.getAllByRole("row")).toHaveLength(5); // header + 4
  expect(screen.getByText("#2")).toBeInTheDocument();
  expect(screen.getByText("Lv. 3")).toBeInTheDocument(); // from 600 XP
  // Ali has 900, Omar just below has 300: (600 - 300) / (900 - 300)
  expect(screen.getByText("Progress to Rank #1")).toBeInTheDocument();
  expect(screen.getByText("50%")).toBeInTheDocument();
});

test("a long name is cut to the space there is, with the full name on hover", async () => {
  const longName = "Muhammad Abdul Rahman Siddiqui Al Hashimi Qureshi";
  mockApi(api, routes({ "GET /leaderboards/global/7": [{ ...board[0], username: longName }, ...board.slice(1)] }));
  renderLeaderboard();

  // jsdom has no layout, so this checks what keeps the table from growing: the cell may not take the name's width.
  const name = within(await screen.findByRole("row", { name: /Muhammad/ })).getByTitle(longName);
  expect(name).toHaveClass("truncate");
  // eslint-disable-next-line testing-library/no-node-access
  expect(name.closest("td")).toHaveClass("max-w-0", "w-full");
  // eslint-disable-next-line testing-library/no-node-access
  expect(name.closest("tr").lastElementChild).toHaveClass("sm:min-w-40"); // or the level bar shrinks to nothing
  expect(screen.getAllByTitle(longName).length).toBeGreaterThan(1); // the podium too
});

test("tells the leader there is nobody left to overtake", async () => {
  mockApi(api, routes({ "GET /leaderboards/global/7": [{ ...board[0], currentUser: true }, { ...board[2], rank: 2 }] }));
  renderLeaderboard();

  expect(await screen.findByText(/You're at the top!/)).toBeInTheDocument();
});

test.each([
  ["this tab", () => progressChanged()],
  ["another tab", () => window.dispatchEvent(new StorageEvent("storage", { key: "intellecta_progress_changed" }))],
])("moves the student up as soon as they earn XP in %s", async (_where, earn) => {
  let data = board;
  mockApi(api, routes({ "GET /leaderboards/global/7": () => data }));
  renderLeaderboard();
  await screen.findByRole("row", { name: /Omar/ });

  data = [{ ...board[1], rank: 1, xp: 950 }, { ...board[0], rank: 2 }, board[2], board[3]];
  act(() => { earn(); });

  expect(await screen.findByText("#1")).toBeInTheDocument();
  expect(within(screen.getByRole("row", { name: /Sara/ })).getByText("950 XP")).toBeInTheDocument();
});

test("comparing with another student updates the insight and the report link", async () => {
  mockApi(api, routes());
  renderLeaderboard();
  expect(await screen.findByText(/leads by/)).toHaveTextContent("Ali leads by 300 XP");

  userEvent.click(screen.getByTitle(/click to change peer/));
  userEvent.paste(screen.getByPlaceholderText("Search students..."), "om");
  expect(screen.queryByRole("button", { name: /Hina/ })).not.toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: /Omar.*Rank #3/ }));
  expect(screen.getByText(/You're ahead of/)).toHaveTextContent("You're ahead of Omar by 300 XP");

  userEvent.click(screen.getByRole("button", { name: "Generate Full Report" }));
  expect(screen.getByText("Report ?userId=7&peerId=3")).toBeInTheDocument();
});

test("the sectional board follows the chosen category", async () => {
  mockApi(api, routes({
    "GET /leaderboards/sectional/7": (_body, url) =>
      url.endsWith("category=Physics") ? [entry(7, "Sara", 1, 50, 3, { currentUser: true })] : [entry(3, "Omar", 1, 80, 2)],
  }));
  renderLeaderboard();
  await screen.findByRole("row", { name: /Omar/ });

  userEvent.click(screen.getByRole("button", { name: "sectional" }));
  expect(await screen.findByText("Rank 1/1")).toBeInTheDocument();
  expect(screen.queryByRole("row", { name: /Omar/ })).not.toBeInTheDocument();

  userEvent.selectOptions(screen.getByRole("combobox"), "Computer Science");
  expect(await screen.findByRole("row", { name: /Omar/ })).toBeInTheDocument();
  expect(api.get).toHaveBeenCalledWith("/leaderboards/sectional/7?category=Computer%20Science");
  expect(screen.getByText(/You're not ranked in/)).toHaveTextContent("Computer Science");
});

test("anonymous mode is saved and the board reloaded", async () => {
  let name = "Sara";
  mockApi(api, routes({
    "GET /leaderboards/global/7": () => [{ ...board[1], username: name }, board[0]],
    "PUT /users/7/profile": () => { name = "Hidden Fox"; return {}; },
  }));
  renderLeaderboard();
  await screen.findByRole("row", { name: /Sara/ });

  userEvent.click(anonymousSwitch());

  expect(await screen.findByRole("row", { name: /Hidden Fox/ })).toBeInTheDocument();
  expect(api.put).toHaveBeenCalledWith("/users/7/profile", { anonymousMode: true });
});

test("an anonymous student can switch back", async () => {
  mockApi(api, routes({ "GET /users/7/profile": { username: "Sara", anonymousMode: true }, "PUT /users/7/profile": {} }));
  renderLeaderboard();
  await screen.findByRole("row", { name: /Sara/ });
  await screen.findByText("You"); // own name is hidden once the setting has loaded

  userEvent.click(anonymousSwitch());

  await waitFor(() => expect(api.put).toHaveBeenCalledWith("/users/7/profile", { anonymousMode: false }));
});

test("an empty board shows placeholders", async () => {
  mockApi(api, routes({ "GET /leaderboards/global/7": [] }));
  renderLeaderboard();

  expect(await screen.findByText("No data available")).toBeInTheDocument();
  expect(screen.getAllByRole("heading", { name: "TBD" })).toHaveLength(3);
});

test("the page survives when the boards cannot be loaded", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /leaderboards/global/7": httpError(500), "GET /leaderboards/sectional/categories": httpError(500) }));
  renderLeaderboard();

  await waitFor(() => expect(logged).toHaveBeenCalledWith("Error fetching global leaderboard:", expect.any(Error)));
  expect(screen.getByRole("heading", { name: "Global Standings" })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "sectional" }));
  expect(await screen.findByRole("option", { name: "Computer Science" })).toBeInTheDocument();
});
