import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import AdminDashboard from "./AdminDashboard";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const dashboard = {
  activeEngagement: 1234, engagementTrend: 12.5, avgFocusScore: 7.25, concurrentSessions: 42,
  weeklyVelocity: [10, 0, 30, 0, 0, 0, 5], peakStudyTimes: Array(42).fill(0),
  alerts: [
    { id: 1, title: "CPU spike", description: "Node 3 is hot", alertType: "CRITICAL", iconType: "ANOMALY", time: "2m ago" },
    { id: 2, title: "Slow queries", description: "p95 over 2s", alertType: "WARNING", iconType: "PERFORMANCE", time: "1h ago" },
  ],
};

const routes = (overrides = {}) => ({ "GET /admin/dashboard": dashboard, ...overrides });

beforeEach(() => {
  logInAs("ADMIN");
  jest.spyOn(console, "warn").mockImplementation(() => {}); // Recharts: jsdom gives charts no size
});

test("shows the platform numbers and alerts", async () => {
  mockApi(api, routes());
  renderPage(<AdminDashboard />);

  expect(await screen.findByRole("heading", { name: (1234).toLocaleString() })).toBeInTheDocument();
  expect(screen.getByText("12.5%")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: (7.25).toFixed(1) })).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "42" })).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "CPU spike" })).toBeInTheDocument();
  expect(screen.getByText("CRITICAL")).toBeInTheDocument();
});

test("dismissing an alert deletes only that one", async () => {
  mockApi(api, routes({ "DELETE /admin/alerts/1": {} }));
  renderPage(<AdminDashboard />);
  await screen.findByRole("heading", { name: "CPU spike" });

  userEvent.click(screen.getAllByTitle("Dismiss alert")[0]);

  await waitFor(() => expect(screen.queryByRole("heading", { name: "CPU spike" })).not.toBeInTheDocument());
  expect(api.delete).toHaveBeenCalledWith("/admin/alerts/1");
  expect(screen.getByRole("heading", { name: "Slow queries" })).toBeInTheDocument();
});

test("an alert that could not be dismissed stays", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "DELETE /admin/alerts/1": httpError(500) }));
  renderPage(<AdminDashboard />);
  await screen.findByRole("heading", { name: "CPU spike" });

  userEvent.click(screen.getAllByTitle("Dismiss alert")[0]);

  await waitFor(() => expect(logged).toHaveBeenCalledWith("Failed to dismiss alert:", expect.any(Error)));
  expect(screen.getByRole("heading", { name: "CPU spike" })).toBeInTheDocument();
});

test("Refresh loads the numbers again", async () => {
  let concurrentSessions = 42;
  mockApi(api, routes({ "GET /admin/dashboard": () => ({ ...dashboard, concurrentSessions }) }));
  renderPage(<AdminDashboard />);
  await screen.findByRole("heading", { name: "42" });

  concurrentSessions = 43;
  userEvent.click(screen.getByRole("button", { name: "Refresh" }));

  expect(await screen.findByRole("heading", { name: "43" })).toBeInTheDocument();
});

test("a quiet platform says there is nothing to show", async () => {
  mockApi(api, routes({
    "GET /admin/dashboard": { activeEngagement: 0, avgFocusScore: 0, concurrentSessions: 0, weeklyVelocity: Array(7).fill(0), alerts: [] },
  }));
  renderPage(<AdminDashboard />);

  expect(await screen.findByText("No alerts at this time.")).toBeInTheDocument();
  expect(screen.getByText("No data available")).toBeInTheDocument();
});

test("the page survives a failed load and can be refreshed", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  let fail = true;
  mockApi(api, routes({ "GET /admin/dashboard": () => (fail ? httpError(500) : dashboard) }));
  renderPage(<AdminDashboard />);
  const refresh = await screen.findByRole("button", { name: "Refresh" });

  fail = false;
  userEvent.click(refresh);

  expect(await screen.findByRole("heading", { name: "CPU spike" })).toBeInTheDocument();
});
