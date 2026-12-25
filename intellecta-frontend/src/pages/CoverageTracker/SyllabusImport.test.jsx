import { fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import CoverageTrackerPage from "./CoverageTrackerPage";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ __esModule: true, default: { fire: jest.fn() } }));

const outline = new File(["%PDF-1.7"], "outline.pdf", { type: "application/pdf" });

function routes(overrides = {}) {
  return {
    "GET /subjects/user/7": [{ id: 1, name: "Physics", semester: "Semester 1" }],
    "GET /topics/subject/1": [],
    "GET /exams/subject/1": [{ id: 5, name: "Final", examDate: "2099-01-01", daysLeft: 20 }],
    "GET /checklist/exam/5": [],
    "GET /ai/status": { available: true, remainingToday: 4 },
    "POST /topics/subject/1/suggestions": {
      topics: [{ title: "Optics", description: "Lenses" }, { title: "Waves", description: "" }],
      alreadyTracked: 2,
    },
    ...overrides,
  };
}

async function openImport(overrides) {
  mockApi(api, routes(overrides));
  renderPage(<CoverageTrackerPage />);
  userEvent.click(await screen.findByRole("button", { name: "Import from a course outline" }));
}

async function suggest() {
  userEvent.upload(await screen.findByLabelText(/Course outline/), outline);
  userEvent.click(screen.getByRole("button", { name: "Suggest topics" }));
}

beforeEach(() => logInAs("STUDENT"));

test("the student edits the suggestions, and only then are they saved", async () => {
  await openImport({ "POST /topics/subject/1/bulk": [] });
  await suggest();

  const second = await screen.findByLabelText("Topic 2");
  expect(screen.getByText(/already track them: 2/)).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledTimes(1);
  expect(api.post.mock.calls[0][1]).toBe(outline);

  userEvent.clear(second);
  userEvent.type(second, "Sound waves");
  userEvent.click(screen.getByRole("button", { name: "Remove topic 1" }));
  userEvent.selectOptions(screen.getByLabelText(/Exam for these topics/), "Final");
  userEvent.click(screen.getByRole("button", { name: "Add 1 topic" }));

  await waitFor(() =>
    expect(api.post).toHaveBeenLastCalledWith("/topics/subject/1/bulk", {
      examId: 5,
      topics: [{ title: "Sound waves", description: null }],
    })
  );
  await waitFor(() => expect(screen.queryByText("Topics from a Course Outline")).not.toBeInTheDocument());
  expect(api.get.mock.calls.filter(([url]) => url === "/topics/subject/1")).toHaveLength(2);
});

test("a topic without a name cannot be saved", async () => {
  await openImport();
  await suggest();

  userEvent.clear(await screen.findByLabelText("Topic 1"));

  expect(screen.getByText(/Give every topic a name/)).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Add 2 topics" })).toBeDisabled();
});

test("shows the server's reason when the outline cannot be read", async () => {
  await openImport({ "POST /topics/subject/1/suggestions": httpError(422, { message: "No topics in this file." }) });
  await suggest();

  expect(await screen.findByRole("alert")).toHaveTextContent("No topics in this file.");
  expect(screen.getByRole("button", { name: "Suggest topics" })).toBeEnabled();
});

test("keeps the student's edits when saving fails", async () => {
  await openImport({ "POST /topics/subject/1/bulk": httpError(500, {}) });
  await suggest();
  userEvent.click(await screen.findByRole("button", { name: "Add 2 topics" }));

  expect(await screen.findByRole("alert")).toHaveTextContent("Could not add the topics");
  expect(screen.getByLabelText("Topic 1")).toHaveValue("Optics");
});

test("refuses a PDF that is too large before sending it", async () => {
  await openImport();
  const large = new File(["%PDF"], "large.pdf", { type: "application/pdf" });
  Object.defineProperty(large, "size", { value: 10 * 1024 * 1024 + 1 });

  fireEvent.change(await screen.findByLabelText(/Course outline/), { target: { files: [large] } });

  expect(screen.getByRole("alert")).toHaveTextContent("too large");
  expect(screen.getByRole("button", { name: "Suggest topics" })).toBeDisabled();
});

test("cannot ask again once today's requests are used up", async () => {
  await openImport({ "GET /ai/status": { available: true, remainingToday: 0 } });

  userEvent.upload(await screen.findByLabelText(/Course outline/), outline);

  expect(screen.getByRole("button", { name: "Suggest topics" })).toBeDisabled();
});

test("says so when AI is not set up", async () => {
  await openImport({ "GET /ai/status": { available: false, remainingToday: 0 } });

  expect(await screen.findByText(/not set up on this server/)).toBeInTheDocument();
});
