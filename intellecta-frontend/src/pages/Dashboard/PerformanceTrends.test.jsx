import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import PerformanceTrends from "./PerformanceTrends";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const bilal = { id: 21, username: "bilal", email: "bilal@example.com", status: "Active", averageScore: 62, quizAttempts: 5, trend: "UP" };
const hina = { id: 22, username: "hina", email: "hina@example.com", status: "Active", averageScore: 0, quizAttempts: 0, trend: "STABLE" };

const trends = {
  totalStudents: 48, overallAverageScore: 73, totalQuizAttempts: 210, weakTopics: ["Recursion", "Joins"],
  performanceOverTime: [{ month: "Jan", score: 70 }],
  subjectBreakdown: [{ subjectName: "Physics", averageScore: 60 }, { subjectName: "Biology", averageScore: 40 }],
  students: [bilal, hina],
};

const routes = (overrides = {}) => ({
  "GET /admin/performance": trends,
  "GET /admin/performance/student/21": { ...bilal, averageScore: 64, trend: "DOWN", scoreHistory: [50, 64] },
  ...overrides,
});

const row = (name) => screen.findByRole("row", { name });

function setDates(container, from, to) {
  // The date inputs have neither a role nor a linked label.
  // eslint-disable-next-line testing-library/no-container, testing-library/no-node-access
  const [fromInput, toInput] = container.querySelectorAll('input[type="date"]');
  fireEvent.change(fromInput, { target: { value: from } });
  fireEvent.change(toInput, { target: { value: to } });
}

beforeEach(() => {
  jest.spyOn(console, "warn").mockImplementation(() => {}); // Recharts: jsdom gives charts no size
  logInAs("ADMIN");
});

test("shows the overall figures, students and weak topics", async () => {
  mockApi(api, routes());
  renderPage(<PerformanceTrends />);

  const first = await row(/bilal@example.com/);
  expect(within(first).getByText("62%")).toBeInTheDocument();
  expect(within(first).getByText("UP")).toBeInTheDocument();
  expect(within(await row(/hina@example.com/)).getByText("—")).toBeInTheDocument(); // no attempts, so no average
  expect(screen.getByRole("heading", { name: "48" })).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "73%" })).toBeInTheDocument();
  expect(screen.getByText("Recursion")).toBeInTheDocument();
  expect(api.get).toHaveBeenCalledWith("/admin/performance", { params: { search: "", from: "", to: "" } });
});

test("selecting a student opens their detail, which can be closed", async () => {
  mockApi(api, routes());
  renderPage(<PerformanceTrends />);

  userEvent.click(await row(/bilal@example.com/));
  expect(await screen.findByText("64%")).toBeInTheDocument();
  expect(screen.getByText("DOWN")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "" }));
  expect(screen.getByText("Select a student to view their performance")).toBeInTheDocument();
});

test("a student whose detail cannot be loaded is reported", async () => {
  mockApi(api, routes({ "GET /admin/performance/student/21": httpError(500) }));
  renderPage(<PerformanceTrends />);

  userEvent.click(await row(/bilal@example.com/));

  expect(await screen.findByText("Failed to load student details.")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Student Detail" })).toBeInTheDocument();
});

test("filters by student and dates until cleared", async () => {
  mockApi(api, routes());
  const { container } = renderPage(<PerformanceTrends />);
  await row(/bilal@example.com/);

  userEvent.paste(screen.getByPlaceholderText("Name or email..."), "bil");
  setDates(container, "2026-01-01", "2026-01-31");
  userEvent.click(screen.getByRole("button", { name: "Apply" }));

  expect(await screen.findByText("Search: bil")).toBeInTheDocument();
  expect(api.get).toHaveBeenCalledWith("/admin/performance", { params: { search: "bil", from: "2026-01-01", to: "2026-01-31" } });

  userEvent.click(screen.getByRole("button", { name: "Clear" }));
  expect(screen.queryByText("Search: bil")).not.toBeInTheDocument();
  expect(screen.getByPlaceholderText("Name or email...")).toHaveValue("");
  await row(/bilal@example.com/);
});

test("refuses a range that ends before it starts", async () => {
  mockApi(api, routes());
  const { container } = renderPage(<PerformanceTrends />);
  await row(/bilal@example.com/);

  setDates(container, "2026-01-31", "2026-01-01");
  userEvent.click(screen.getByRole("button", { name: "Apply" }));

  expect(screen.getByText("Start date cannot be after end date.")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Clear" })).not.toBeInTheDocument();
});

test("subjects can be picked for the study time chart", async () => {
  mockApi(api, routes());
  renderPage(<PerformanceTrends />);
  await row(/bilal@example.com/);

  userEvent.click(screen.getByRole("button", { name: "All Subjects" }));
  userEvent.click(screen.getByRole("checkbox", { name: "Physics" }));
  expect(screen.getByRole("button", { name: "1 selected" })).toBeInTheDocument();
  expect(screen.getByRole("checkbox", { name: "Biology" })).not.toBeChecked();

  userEvent.click(screen.getByRole("button", { name: "Clear selection" }));
  expect(screen.getByRole("button", { name: "All Subjects" })).toBeInTheDocument();
});

test("explains what is missing before anyone has taken a quiz", async () => {
  mockApi(api, routes({ "GET /admin/performance": { totalStudents: 0, performanceOverTime: [], subjectBreakdown: [], students: [], weakTopics: [] } }));
  renderPage(<PerformanceTrends />);

  expect(await screen.findByText("No students found.")).toBeInTheDocument();
  expect(screen.getByText(/Performance data will appear here/)).toBeInTheDocument();
  expect(screen.getByText(/Weak topics will appear here/)).toBeInTheDocument();
});

test("a failed load is reported and can be retried", async () => {
  let fail = true;
  mockApi(api, routes({ "GET /admin/performance": () => (fail ? httpError(500) : trends) }));
  renderPage(<PerformanceTrends />);
  expect(await screen.findByText("Failed to load performance data.")).toBeInTheDocument();
  await waitFor(() => expect(screen.getByRole("button", { name: "Refresh" })).toBeEnabled());

  fail = false;
  userEvent.click(screen.getByRole("button", { name: "Refresh" }));

  expect(await row(/bilal@example.com/)).toBeInTheDocument();
});

describe("export", () => {
  const { createObjectURL, revokeObjectURL } = window.URL;

  beforeEach(() => {
    window.URL.createObjectURL = jest.fn(() => "blob:trends");
    window.URL.revokeObjectURL = jest.fn();
  });

  afterEach(() => Object.assign(window.URL, { createObjectURL, revokeObjectURL }));

  test("downloads performance_trends.csv", async () => {
    let filename;
    jest.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function click() { filename = this.download; });
    mockApi(api, routes({ "GET /admin/performance/export": "a,b" }));
    renderPage(<PerformanceTrends />);
    await row(/bilal@example.com/);

    userEvent.click(screen.getByRole("button", { name: "Export Trends" }));

    expect(await screen.findByText("Trends exported successfully.")).toBeInTheDocument();
    expect(filename).toBe("performance_trends.csv");
  });

  test("reports a failed export", async () => {
    mockApi(api, routes({ "GET /admin/performance/export": httpError(500) }));
    renderPage(<PerformanceTrends />);
    await row(/bilal@example.com/);

    userEvent.click(screen.getByRole("button", { name: "Export Trends" }));

    expect(await screen.findByText("Failed to export trends.")).toBeInTheDocument();
  });
});
