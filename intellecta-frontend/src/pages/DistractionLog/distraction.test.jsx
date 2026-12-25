/* eslint-disable testing-library/no-container, testing-library/no-node-access -- the page has controls with no label or role */
import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import AnalyticsDashboard from "./distraction";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

// Noon local time, so the day is the same whatever the zone.
function daysAgo(days) {
  const date = new Date();
  date.setDate(date.getDate() - days);
  date.setHours(12, 0, 0, 0);
  return date;
}
const inputValue = (date) =>
  [date.getFullYear(), String(date.getMonth() + 1).padStart(2, "0"), String(date.getDate()).padStart(2, "0")].join("-");

const log = (id, reason, duration, days, impact = "MODERATE") => ({
  id, reason, duration, impact, loggedAt: daysAgo(days).toISOString(),
});

const logs = [
  log(1, "Instagram reels", "50 min", 0, "HIGH"),
  log(2, "Scrolling Twitter", "30 min", 1, "HIGH"),
  log(3, "Phone call", null, 2),
  log(4, "Snack run", "10 min", 20, "LOW"),
];

// The first row is the header.
const loggedReasons = () =>
  screen.getAllByRole("row").slice(1).map((row) => within(row).getAllByRole("cell")[3].textContent);

// The value printed under a summary card's title.
const card = (title) => screen.getByRole("heading", { name: title }).parentElement;

const pickRange = (current, next) => {
  userEvent.click(screen.getByRole("button", { name: current }));
  userEvent.click(screen.getByRole("button", { name: next }));
};

beforeEach(() => logInAs("STUDENT"));

test("sums up the last seven days, newest first", async () => {
  mockApi(api, { "GET /distractions/user/7/logs": [logs[2], logs[0], logs[3], logs[1]] });
  renderPage(<AnalyticsDashboard />);

  expect(await screen.findByText("Instagram reels")).toBeInTheDocument();
  expect(loggedReasons()).toEqual(["Instagram reels", "Scrolling Twitter", "Phone call"]);
  expect(card("Time Lost")).toHaveTextContent("1h 20m");
  expect(screen.getByText("3 distractions in range")).toBeInTheDocument();
  expect(card("Prime Trigger")).toHaveTextContent("Social Media");
  expect(screen.getByText("67%")).toBeInTheDocument();
  expect(screen.getByText("mostly high impact")).toBeInTheDocument();
});

test("entries around midnight show the day and time of the student's own clock", async () => {
  const lateYesterday = daysAgo(1);
  lateYesterday.setHours(23, 50);
  const earlyToday = daysAgo(0);
  earlyToday.setHours(0, 10);
  mockApi(api, {
    "GET /distractions/user/7/logs": [
      { ...logs[0], id: 1, reason: "Early", loggedAt: earlyToday.toISOString() },
      { ...logs[0], id: 2, reason: "Late", loggedAt: lateYesterday.toISOString() },
    ],
  });
  renderPage(<AnalyticsDashboard />);

  const day = (date) => date.toLocaleDateString("en-US", { month: "short", day: "numeric", year: "numeric" });
  expect(await screen.findByRole("row", { name: /Early/ })).toHaveTextContent("12:10 AM");
  expect(screen.getByRole("row", { name: /Early/ })).toHaveTextContent(day(earlyToday));
  expect(screen.getByRole("row", { name: /Late/ })).toHaveTextContent("11:50 PM");
  expect(screen.getByRole("row", { name: /Late/ })).toHaveTextContent(day(lateYesterday));

  pickRange("Last 7 Days", "Today");
  expect(loggedReasons()).toEqual(["Early"]);
});

test("entries without a duration show a dash and are left out of the average", async () => {
  mockApi(api, { "GET /distractions/user/7/logs": logs });
  renderPage(<AnalyticsDashboard />);
  await screen.findByText("Phone call");

  expect(within(screen.getByRole("row", { name: /Phone call/ })).getByText("—")).toBeInTheDocument();
  // (50 + 30) / 2, not / 3
  expect(card("Avg. Distraction")).toHaveTextContent("40m");
});

test("changing the date range changes the log and the totals", async () => {
  mockApi(api, { "GET /distractions/user/7/logs": logs });
  renderPage(<AnalyticsDashboard />);
  await screen.findByText("Phone call");

  pickRange("Last 7 Days", "Last 30 Days");
  expect(loggedReasons()).toContain("Snack run");
  expect(card("Time Lost")).toHaveTextContent("1h 30m");

  pickRange("Last 30 Days", "Today");
  expect(loggedReasons()).toEqual(["Instagram reels"]);
});

test("a custom range includes both of its end days", async () => {
  mockApi(api, { "GET /distractions/user/7/logs": logs });
  const { container } = renderPage(<AnalyticsDashboard />);
  await screen.findByText("Phone call");

  userEvent.click(screen.getByRole("button", { name: "Last 7 Days" }));
  const [start, end] = container.querySelectorAll('input[type="date"]');
  fireEvent.change(start, { target: { value: inputValue(daysAgo(2)) } });
  fireEvent.change(end, { target: { value: inputValue(daysAgo(1)) } });

  expect(loggedReasons()).toEqual(["Scrolling Twitter", "Phone call"]);
});

test("filtering by trigger keeps only that trigger's entries", async () => {
  mockApi(api, { "GET /distractions/user/7/logs": logs });
  renderPage(<AnalyticsDashboard />);
  await screen.findByText("Phone call");

  userEvent.click(screen.getByRole("button", { name: "Filter Logs" }));
  userEvent.click(screen.getByRole("button", { name: "Notifications" }));

  expect(loggedReasons()).toEqual(["Phone call"]);
});

test("shows empty states when nothing was logged", async () => {
  mockApi(api, { "GET /distractions/user/7/logs": [] });
  renderPage(<AnalyticsDashboard />);
  await waitFor(() => expect(api.get).toHaveBeenCalledWith("/distractions/user/7/logs"));

  expect(screen.getByText("No Triggers Found")).toBeInTheDocument();
  expect(screen.getByText("No leaks in this period")).toBeInTheDocument();
  expect(card("Time Lost")).toHaveTextContent("0m");
});

test("survives a failed request", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /distractions/user/7/logs": new Error("offline") });
  renderPage(<AnalyticsDashboard />);

  await waitFor(() => expect(console.error).toHaveBeenCalledWith("Error fetching logs:", expect.any(Error)));
  expect(screen.getByRole("heading", { name: "Distraction Analytics" })).toBeInTheDocument();
  expect(screen.getByText("No Triggers Found")).toBeInTheDocument();
});

test("sends a visitor who is not logged in to the login page", async () => {
  localStorage.clear();
  mockApi(api);
  renderPage(
    <Routes>
      <Route path="/distractions" element={<AnalyticsDashboard />} />
      <Route path="/login" element={<p>login page</p>} />
    </Routes>,
    { route: "/distractions" }
  );

  expect(await screen.findByText("login page")).toBeInTheDocument();
});
