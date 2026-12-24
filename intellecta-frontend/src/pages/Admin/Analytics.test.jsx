import { fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import AnalyticsPage from "./Analytics";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const analytics = {
  totalUsers: 50, studentCount: 47, adminCount: 3, activeUsers: 20, activeUserPercentage: 40, totalQuizzesTaken: 88,
  averageQuizScore: 71, totalQuestions: 130, distractionsPerHour: 2.5, distractionTrend: "Falling", focusHistory: [],
};

const routes = (overrides = {}) => ({
  "GET /admin/analytics": analytics,
  "GET /admin/audit": [{ timestamp: "10:02", userId: "U-7", event: "Focus session", status: "COMPLETED" }],
  "GET /admin/integrity": { systemLoad: 23, nodeStatus: "Degraded" },
  ...overrides,
});

// The page opens on the last thirty days, so the clock is fixed.
const from = () => screen.getByDisplayValue("2026-03-01");
const to = () => screen.getByDisplayValue("2026-03-31");

beforeEach(() => {
  jest.useFakeTimers().setSystemTime(new Date("2026-03-31T12:00:00Z"));
  jest.spyOn(console, "warn").mockImplementation(() => {}); // Recharts: jsdom gives charts no size
  logInAs("ADMIN");
});

afterEach(() => jest.useRealTimers());

test("shows user, quiz and system figures with the audit log", async () => {
  mockApi(api, routes());
  renderPage(<AnalyticsPage />);

  expect(await screen.findByText("47 students · 3 admins")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "50" })).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "88" })).toBeInTheDocument();
  expect(screen.getByText("Avg score: 71%")).toBeInTheDocument();
  expect(screen.getByText("20/50 active")).toBeInTheDocument();
  expect(await screen.findByText("Degraded")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "23%" })).toBeInTheDocument();
  expect(await screen.findByRole("row", { name: "10:02 U-7 Focus session COMPLETED" })).toBeInTheDocument();
  expect(api.get).toHaveBeenCalledWith("/admin/analytics", { params: { from: "", to: "" } });
});

test("applying a date range filters the figures until it is cleared", async () => {
  mockApi(api, routes());
  renderPage(<AnalyticsPage />);
  await screen.findByText("20/50 active");

  fireEvent.change(from(), { target: { value: "2026-03-10" } });
  userEvent.click(screen.getByRole("button", { name: "Apply Filter" }));
  expect(await screen.findByText("Filtered: 2026-03-10 → 2026-03-31")).toBeInTheDocument();
  expect(api.get).toHaveBeenCalledWith("/admin/analytics", { params: { from: "2026-03-10", to: "2026-03-31" } });

  userEvent.click(screen.getByRole("button", { name: "Clear" }));
  expect(screen.queryByText(/^Filtered/)).not.toBeInTheDocument();
  expect(from()).toBeInTheDocument();
  await waitFor(() => expect(screen.getByRole("button", { name: "Live Update" })).toBeEnabled());
});

test("refuses a range that ends before it starts", async () => {
  mockApi(api, routes());
  renderPage(<AnalyticsPage />);
  await screen.findByText("20/50 active");

  fireEvent.change(to(), { target: { value: "2026-02-01" } });
  userEvent.click(screen.getByRole("button", { name: "Apply Filter" }));

  expect(screen.getByText("Start date cannot be after end date.")).toBeInTheDocument();
  expect(screen.queryByText(/^Filtered/)).not.toBeInTheDocument();
  expect(api.get).not.toHaveBeenCalledWith("/admin/analytics", { params: { from: "2026-03-01", to: "2026-02-01" } });
});

test("Live Update loads the figures again", async () => {
  let totalQuestions = 130;
  mockApi(api, routes({ "GET /admin/analytics": () => ({ ...analytics, totalQuestions }) }));
  renderPage(<AnalyticsPage />);
  await screen.findByRole("heading", { name: "130" });

  totalQuestions = 131;
  userEvent.click(screen.getByRole("button", { name: "Live Update" }));

  expect(await screen.findByRole("heading", { name: "131" })).toBeInTheDocument();
});

test("says so when there is no history or audit log", async () => {
  mockApi(api, routes({ "GET /admin/audit": [] }));
  renderPage(<AnalyticsPage />);

  expect(await screen.findByText("No session logs available.")).toBeInTheDocument();
  expect(await screen.findByText("No data available")).toBeInTheDocument();
});

test("one failed request is reported and the rest still shows", async () => {
  mockApi(api, routes({ "GET /admin/analytics": httpError(500) }));
  renderPage(<AnalyticsPage />);

  expect(await screen.findByText("Failed to load analytics.")).toBeInTheDocument();
  expect(await screen.findByRole("row", { name: /Focus session/ })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Live Update" })).toBeEnabled();
});

describe("export", () => {
  const { createObjectURL, revokeObjectURL } = window.URL;

  beforeEach(() => {
    window.URL.createObjectURL = jest.fn(() => "blob:analytics");
    window.URL.revokeObjectURL = jest.fn();
  });

  afterEach(() => Object.assign(window.URL, { createObjectURL, revokeObjectURL }));

  test("downloads analytics.csv for the applied range", async () => {
    let filename;
    jest.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function click() { filename = this.download; });
    mockApi(api, routes({ "GET /admin/analytics/export": "a,b" }));
    renderPage(<AnalyticsPage />);
    await screen.findByText("20/50 active");
    userEvent.click(screen.getByRole("button", { name: "Apply Filter" }));

    userEvent.click(screen.getByRole("button", { name: "Export Report" }));

    expect(await screen.findByText("Report downloaded.")).toBeInTheDocument();
    expect(filename).toBe("analytics.csv");
    expect(api.get).toHaveBeenCalledWith("/admin/analytics/export", {
      params: { from: "2026-03-01", to: "2026-03-31" }, responseType: "blob",
    });
  });

  test("reports a failed export", async () => {
    mockApi(api, routes({ "GET /admin/analytics/export": httpError(500) }));
    renderPage(<AnalyticsPage />);
    await screen.findByText("20/50 active");

    userEvent.click(screen.getByRole("button", { name: "Export Report" }));

    expect(await screen.findByText("Failed to export report.")).toBeInTheDocument();
  });
});
