import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import ManageQuizzes from "./ManageQuizzes";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ fire: jest.fn() })); // the real module injects a stylesheet that slows every role query

const submission = {
  id: 31, quiz: { topic: "Cell Biology", category: "Biology" }, user: { username: "Bilal" }, endTime: "2026-01-10T12:00:00",
};

const detail = {
  attemptId: 31, quizTopic: "Cell Biology", quizCategory: "Biology", studentName: "Bilal",
  questions: [
    { id: 1, type: "OBJECTIVE", text: "Powerhouse of the cell?", options: ["Nucleus", "Mitochondria"], correctOptionIndex: 1, selectedOptionIndex: 0 },
    { id: 2, type: "DESCRIPTIVE", text: "Describe osmosis.", studentAnswer: "Water moves", modelAnswer: "Diffusion of water", maxMarks: 5, awardedMarks: null },
  ],
};

const routes = (overrides = {}) => ({
  "GET /admin/quiz-submissions": [submission],
  "GET /admin/quiz-submissions/31": detail,
  ...overrides,
});

async function openSubmission() {
  userEvent.click(await screen.findByRole("button", { name: /Cell Biology/ }));
  await screen.findByText("Describe osmosis.");
}

beforeEach(() => {
  logInAs("ADMIN");
  Swal.fire.mockResolvedValue({ isConfirmed: true });
});

test("lists pending submissions with the student's name", async () => {
  mockApi(api, routes());
  renderPage(<ManageQuizzes />);

  const row = await screen.findByRole("button", { name: /Cell Biology/ });
  expect(row).toHaveTextContent("Biology • Bilal");
  expect(row).toHaveTextContent("Pending");
});

test("opening a submission shows the answers next to the model answer", async () => {
  mockApi(api, routes());
  renderPage(<ManageQuizzes />);
  await openSubmission();

  expect(screen.getByText("Student: Bilal")).toBeInTheDocument();
  expect(screen.getByText("Water moves")).toBeInTheDocument();
  expect(screen.getByText("Diffusion of water")).toBeInTheDocument();
  expect(screen.getByText("Student's choice")).toBeInTheDocument();
  expect(screen.getByRole("spinbutton")).toHaveValue(0);
});

test("saving posts the marks and returns to the refreshed list", async () => {
  let pending = [submission];
  mockApi(api, routes({
    "GET /admin/quiz-submissions": () => pending,
    "POST /admin/quiz-submissions/31/grade": () => { pending = []; return {}; },
  }));
  renderPage(<ManageQuizzes />);
  await openSubmission();

  userEvent.type(screen.getByRole("spinbutton"), "{selectall}4");
  userEvent.click(screen.getByRole("button", { name: "Save & Publish Grade" }));

  expect(await screen.findByText("No Pending Submissions")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/admin/quiz-submissions/31/grade", { attemptId: 31, questionMarks: { 2: 4 } });
  expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Graded!" }));
});

test("a failed save reports the error and keeps the marks on screen", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "POST /admin/quiz-submissions/31/grade": httpError(500) }));
  renderPage(<ManageQuizzes />);
  await openSubmission();

  userEvent.type(screen.getByRole("spinbutton"), "{selectall}3");
  userEvent.click(screen.getByRole("button", { name: "Save & Publish Grade" }));

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Error", icon: "error" })));
  expect(screen.getByRole("spinbutton")).toHaveValue(3);
  expect(await screen.findByRole("button", { name: "Save & Publish Grade" })).toBeEnabled();
});

test("Back leaves the submission without saving", async () => {
  mockApi(api, routes());
  renderPage(<ManageQuizzes />);
  await openSubmission();

  userEvent.click(screen.getByRole("button", { name: "Back" }));

  expect(screen.getByRole("button", { name: /Cell Biology/ })).toBeInTheDocument();
  expect(screen.queryByText("Describe osmosis.")).not.toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();
});

test("Refresh fetches the list again", async () => {
  let pending = [];
  mockApi(api, routes({ "GET /admin/quiz-submissions": () => pending }));
  renderPage(<ManageQuizzes />);
  await screen.findByText("No Pending Submissions");

  pending = [submission];
  userEvent.click(screen.getByRole("button", { name: /Refresh/ }));

  expect(await screen.findByRole("button", { name: /Cell Biology/ })).toBeInTheDocument();
});

test("the page survives a failed list request", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /admin/quiz-submissions": httpError(500) }));
  renderPage(<ManageQuizzes />);

  await waitFor(() => expect(screen.queryByText("Loading submissions...")).not.toBeInTheDocument());
  expect(screen.getByRole("heading", { name: /Quiz Submissions/ })).toBeInTheDocument();
});
