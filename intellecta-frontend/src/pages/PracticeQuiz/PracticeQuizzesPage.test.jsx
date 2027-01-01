import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import PracticeQuizzesPage from "./PracticeQuizzesPage";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ fire: jest.fn() }));

const question = (text, extra = {}) => ({
  text, options: ["Light", "Sand"], correctOptionIndex: 0, explanation: "See the note.", ...extra,
});
const draft = { title: "Plants", questions: [question("What do plants absorb?"), question("What is sugar?")] };

const mock = (routes = {}) =>
  mockApi(api, {
    "GET /ai/status": { available: true, remainingToday: 20 },
    "GET /notes/user/7": [{ id: 3, title: "Plants" }],
    "GET /practice-quizzes": [{ id: 9, title: "Cells", questionCount: 1, createdAt: "2026-01-01T00:00:00Z" }],
    "POST /practice-quizzes/draft": draft,
    ...routes,
  });

const createDraft = async () => {
  userEvent.selectOptions(await screen.findByLabelText("Note"), "3");
  userEvent.selectOptions(screen.getByLabelText("Questions"), "3");
  userEvent.click(screen.getByRole("button", { name: "Create draft" }));
  await screen.findByRole("heading", { name: "Review your draft" });
};

beforeEach(() => {
  logInAs("STUDENT");
  Swal.fire.mockReset();
});

test("a draft is saved only after the student has reviewed and corrected it", async () => {
  mock({ "POST /practice-quizzes": { id: 10 } });
  renderPage(<PracticeQuizzesPage />);
  await createDraft();
  expect(api.post).toHaveBeenCalledTimes(1);
  expect(api.post).toHaveBeenCalledWith("/practice-quizzes/draft", { noteId: 3, questionCount: 3 }, expect.anything());

  userEvent.clear(screen.getByLabelText("Answer 2 of question 1"));
  expect(screen.getByRole("button", { name: "Save quiz" })).toBeDisabled();
  userEvent.type(screen.getByLabelText("Answer 2 of question 1"), "Water");
  userEvent.click(screen.getByLabelText("Answer 2 of question 1 is right"));
  userEvent.click(screen.getByRole("button", { name: "Remove question 2" }));
  userEvent.click(screen.getByRole("button", { name: "Save quiz" }));

  await screen.findByRole("heading", { name: "Saved quizzes" });
  expect(api.post).toHaveBeenLastCalledWith("/practice-quizzes", {
    title: "Plants",
    questions: [question("What do plants absorb?", { options: ["Light", "Water"], correctOptionIndex: 1 })],
  });
});

test("discarding a draft saves nothing", async () => {
  mock();
  renderPage(<PracticeQuizzesPage />);
  await createDraft();
  userEvent.click(screen.getByRole("button", { name: "Discard" }));

  expect(screen.getByRole("heading", { name: "Saved quizzes" })).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledTimes(1);
});

test("a draft survives a failed save", async () => {
  mock({ "POST /practice-quizzes": httpError(500) });
  renderPage(<PracticeQuizzesPage />);
  await createDraft();
  userEvent.click(screen.getByRole("button", { name: "Save quiz" }));

  await waitFor(() => expect(Swal.fire).toHaveBeenCalled());
  expect(screen.getByLabelText("Question 1")).toHaveValue("What do plants absorb?");
});

test("shows the server's reason when a draft cannot be made", async () => {
  mock({ "POST /practice-quizzes/draft": httpError(400, { message: "This note is too short for a quiz." }) });
  renderPage(<PracticeQuizzesPage />);
  userEvent.selectOptions(await screen.findByLabelText("Note"), "3");
  userEvent.click(screen.getByRole("button", { name: "Create draft" }));

  await waitFor(() =>
    expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ text: "This note is too short for a quiz." }))
  );
});

test("drafts are off without an AI key, and saved quizzes still work", async () => {
  mock({ "GET /ai/status": { available: false, remainingToday: 20 } });
  renderPage(<PracticeQuizzesPage />);

  expect(await screen.findByText(/not set up on this server/)).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Create draft" })).not.toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Practise Cells" })).toBeEnabled();
});

test("drafts stop at the daily limit", async () => {
  mock({ "GET /ai/status": { available: true, remainingToday: 0 } });
  renderPage(<PracticeQuizzesPage />);
  userEvent.selectOptions(await screen.findByLabelText("Note"), "3");

  expect(screen.getByRole("button", { name: "Create draft" })).toBeDisabled();
});

test("practising marks the answers and can be repeated", async () => {
  mock({ "GET /practice-quizzes/9": { id: 9, ...draft } });
  renderPage(<PracticeQuizzesPage />);
  userEvent.click(await screen.findByRole("button", { name: "Practise Cells" }));
  const [first, second] = await screen.findAllByRole("group");
  userEvent.click(within(first).getByLabelText("Light"));
  expect(screen.getByRole("button", { name: "Check answers" })).toBeDisabled();
  userEvent.click(within(second).getByLabelText("Sand"));
  userEvent.click(screen.getByRole("button", { name: "Check answers" }));

  expect(screen.getByText("You got 1 of 2 right.")).toBeInTheDocument();
  expect(within(second).getByText(/The right answer is "Light"/)).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Try again" }));
  expect(within(first).getByLabelText("Light")).not.toBeChecked();
});

test("a quiz is deleted only after confirming", async () => {
  mock({ "DELETE /practice-quizzes/9": {} });
  renderPage(<PracticeQuizzesPage />);
  userEvent.click(await screen.findByRole("button", { name: "Delete Cells" }));
  expect(api.delete).not.toHaveBeenCalled();
  userEvent.click(screen.getByRole("button", { name: "Delete" }));

  expect(await screen.findByText("You have no practice quizzes yet.")).toBeInTheDocument();
});

test("a failed load can be tried again", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  let quizzes = httpError(500);
  mock({ "GET /practice-quizzes": () => quizzes });
  renderPage(<PracticeQuizzesPage />);
  await screen.findByText("Could not load your practice quizzes.");

  quizzes = [];
  userEvent.click(screen.getByRole("button", { name: "Try again" }));
  expect(await screen.findByText("You have no practice quizzes yet.")).toBeInTheDocument();
});
