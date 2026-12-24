import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import CoverageTrackerPage from "./CoverageTrackerPage";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const physics = { id: 1, name: "Physics", semester: "Semester 1" };
const chemistry = { id: 2, name: "Chemistry", semester: "Semester 1" };

const topic = (id, title, status, examId = null) => ({ id, title, status, examId, description: "", subjectId: 1 });

function routes(overrides = {}) {
  return {
    "GET /subjects/user/7": [physics, chemistry],
    "GET /topics/subject/1": [topic(10, "Optics", "NOT_STARTED"), topic(11, "Waves", "MASTERED")],
    "GET /topics/subject/2": [],
    "GET /exams/subject/1": [],
    "GET /exams/subject/2": [],
    ...overrides,
  };
}

beforeEach(() => logInAs("STUDENT"));

test("shows the first subject with its topics and weighted progress", async () => {
  mockApi(api, routes());
  renderPage(<CoverageTrackerPage />);

  expect(await screen.findByText("Optics")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Physics" })).toBeInTheDocument();
  // (0 + 100) / 2
  expect(screen.getAllByText("50%").length).toBeGreaterThan(0);
});

test("switching subject loads that subject's topics", async () => {
  mockApi(api, routes({ "GET /topics/subject/2": [topic(20, "Acids", "REVIEWED")] }));
  renderPage(<CoverageTrackerPage />);
  await screen.findByText("Optics");

  userEvent.click(screen.getByRole("button", { name: "Physics" }));
  userEvent.click(screen.getByRole("button", { name: /Chemistry/ }));

  expect(await screen.findByText("Acids")).toBeInTheDocument();
  expect(screen.queryByText("Optics")).not.toBeInTheDocument();
});

test("clicking a status saves the next status and moves the progress", async () => {
  let optics = "NOT_STARTED";
  mockApi(api, routes({
    "GET /topics/subject/1": () => [topic(10, "Optics", optics)],
    "PUT /topics/bulk-status": (body) => { optics = body.updates[0].status; return {}; },
  }));
  renderPage(<CoverageTrackerPage />);
  await screen.findByText("Optics");

  userEvent.click(screen.getByRole("button", { name: "NOT STARTED" }));

  await waitFor(() => expect(screen.getAllByText("25%").length).toBeGreaterThan(0));
  expect(api.put).toHaveBeenCalledWith("/topics/bulk-status", { updates: [{ id: 10, status: "IN_PROGRESS" }] });
});

test("a failed status save puts the old status back", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({
    "GET /topics/subject/1": [topic(10, "Optics", "NOT_STARTED")],
    "PUT /topics/bulk-status": new Error("offline"),
  }));
  renderPage(<CoverageTrackerPage />);
  await screen.findByText("Optics");

  userEvent.click(screen.getByRole("button", { name: "NOT STARTED" }));

  await waitFor(() => expect(api.put).toHaveBeenCalled());
  expect(await screen.findByRole("button", { name: "NOT STARTED" })).toBeInTheDocument();
});

test("says so when there are no subjects", async () => {
  mockApi(api, { "GET /subjects/user/7": [] });
  renderPage(<CoverageTrackerPage />);

  userEvent.click(await screen.findByRole("button", { name: "Select Subject" }));

  expect(screen.getByText("No subjects yet.")).toBeInTheDocument();
});
