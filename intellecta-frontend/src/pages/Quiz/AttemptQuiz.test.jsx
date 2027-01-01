import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import Swal from "sweetalert2";
import AttemptQuiz from "./AttemptQuiz";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ fire: jest.fn() })); // the real module injects a stylesheet that slows every role query

const quiz = {
  id: 5, topic: "Algebra", timeLimit: 2, attempted: false,
  questions: [
    { id: 51, text: "2 + 2?", questionType: "OBJECTIVE", options: ["3", "4"], maxMarks: 1 },
    { id: 52, text: "Explain a group.", questionType: "DESCRIPTIVE", maxMarks: 5 },
  ],
};

const routes = (overrides = {}) => ({ "GET /quizzes/5": quiz, "POST /quizzes/submit": {}, ...overrides });

function renderAttempt() {
  return renderPage(
    <Routes>
      <Route path="/AttemptQuiz" element={<AttemptQuiz />} />
      <Route path="/quiz" element={<p>Quiz list</p>} />
      <Route path="/results" element={<p>Results page</p>} />
      <Route path="/notes" element={<p>Notes page</p>} />
    </Routes>,
    { route: "/AttemptQuiz?id=5" }
  );
}

beforeEach(() => {
  logInAs("STUDENT");
  Swal.fire.mockResolvedValue({ isConfirmed: true });
});

afterEach(() => jest.useRealTimers());

test("shows the first question and the quiz's own time limit", async () => {
  mockApi(api, routes());
  renderAttempt();

  expect(await screen.findByRole("heading", { name: "2 + 2?" })).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Question 1 of 2" })).toBeInTheDocument();
  expect(screen.getByText("+1 Mark")).toBeInTheDocument();
  expect(screen.getByText("02:00")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: /Previous/ })).toBeDisabled();
  expect(api.get).toHaveBeenCalledWith("/quizzes/5?userId=7");
});

test("submits the chosen option and the written answer, then opens the results", async () => {
  mockApi(api, routes());
  renderAttempt();
  await screen.findByRole("heading", { name: "2 + 2?" });

  userEvent.click(screen.getByRole("button", { name: "B 4" }));
  userEvent.click(screen.getByRole("button", { name: /Save & Next/ }));
  userEvent.paste(screen.getByPlaceholderText("Type your answer here..."), "A set");
  userEvent.click(screen.getByRole("button", { name: "Finish Quiz" }));
  userEvent.click(screen.getByRole("button", { name: "Confirm Submission" }));

  expect(await screen.findByText("Results page")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledTimes(1);
  expect(api.post).toHaveBeenCalledWith("/quizzes/submit", {
    userId: 7, quizId: 5, answers: { 51: 1 }, textAnswers: { 52: "A set" }, startedAt: expect.any(Number),
  });
  expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ text: expect.stringContaining("once grading is complete") }));
});

test("the review counts answered, unanswered and marked questions", async () => {
  const objective = (id, text) => ({ id, text, questionType: "OBJECTIVE", options: ["Yes", "No"] });
  mockApi(api, routes({
    "GET /quizzes/5": { ...quiz, questions: [61, 62, 63, 64].map((id) => objective(id, `Question text ${id}`)) },
  }));
  renderAttempt();
  await screen.findByRole("heading", { name: "Question text 61" });

  userEvent.click(screen.getByRole("button", { name: "B No" }));
  userEvent.click(screen.getByRole("button", { name: /Review Later/ }));
  userEvent.click(screen.getByRole("button", { name: /Save & Next/ }));
  userEvent.click(screen.getByRole("button", { name: /Review Later/ }));
  userEvent.click(screen.getByRole("button", { name: "4" }));
  userEvent.click(screen.getByRole("button", { name: "Finish Quiz" }));

  expect(screen.getByText("1", { selector: "p" })).toBeInTheDocument(); // answered
  expect(screen.getByText("3", { selector: "p" })).toBeInTheDocument(); // unanswered
  expect(screen.getByText("2", { selector: "p" })).toBeInTheDocument(); // marked
});

test("submits by itself when the time runs out", async () => {
  jest.useFakeTimers();
  mockApi(api, routes({ "GET /quizzes/5": { ...quiz, timeLimit: 1 } }));
  renderAttempt();
  await screen.findByRole("heading", { name: "2 + 2?" });
  userEvent.click(screen.getByRole("button", { name: "A 3" }));

  for (let second = 0; second < 59; second += 1) act(() => { jest.advanceTimersByTime(1000); });
  expect(screen.getByText("00:01")).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();

  act(() => { jest.advanceTimersByTime(1000); });

  expect(await screen.findByText("Results page")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledTimes(1);
  expect(api.post).toHaveBeenCalledWith("/quizzes/submit", expect.objectContaining({ answers: { 51: 0 } }));
});

test("a failed submission shows the server's reason and lets the student retry", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  let attempts = 0;
  mockApi(api, routes({
    "POST /quizzes/submit": () => { attempts += 1; return attempts === 1 ? httpError(400, { message: "Quiz is closed" }) : {}; },
  }));
  renderAttempt();
  await screen.findByRole("heading", { name: "2 + 2?" });
  userEvent.click(screen.getByRole("button", { name: /Save & Next/ }));
  userEvent.click(screen.getByRole("button", { name: "Finish Quiz" }));

  userEvent.click(screen.getByRole("button", { name: "Confirm Submission" }));
  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Submission Error", text: "Quiz is closed" })));
  expect(screen.queryByText("Results page")).not.toBeInTheDocument();

  userEvent.click(await screen.findByRole("button", { name: "Confirm Submission" }));
  expect(await screen.findByText("Results page")).toBeInTheDocument();
});

test("leaving through the menu submits first, then goes where the student was heading", async () => {
  mockApi(api, routes());
  renderAttempt();
  await screen.findByRole("heading", { name: "2 + 2?" });

  userEvent.click(screen.getByRole("link", { name: "All Notes" }));

  expect(await screen.findByText("Notes page")).toBeInTheDocument();
  expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Exit Quiz?" }));
  expect(api.post).toHaveBeenCalledWith("/quizzes/submit", expect.objectContaining({ quizId: 5 }));
});

test("declining to leave keeps the quiz open and submits nothing", async () => {
  Swal.fire.mockResolvedValue({ isConfirmed: false });
  mockApi(api, routes());
  renderAttempt();
  await screen.findByRole("heading", { name: "2 + 2?" });

  userEvent.click(screen.getByRole("link", { name: "All Notes" }));

  await waitFor(() => expect(Swal.fire).toHaveBeenCalled());
  expect(screen.getByRole("heading", { name: "2 + 2?" })).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();
});

test("an already attempted quiz sends the student back to the list", async () => {
  mockApi(api, routes({ "GET /quizzes/5": { ...quiz, attempted: true } }));
  renderAttempt();

  expect(await screen.findByText("Quiz list")).toBeInTheDocument();
  expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Already Attempted" }));
});

test("a quiz that fails to load shows no questions and submits nothing", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /quizzes/5": httpError(500) }));
  renderAttempt();

  await waitFor(() => expect(logged).toHaveBeenCalledWith("Error fetching quiz:", expect.any(Error)));
  expect(screen.queryByRole("button", { name: "Finish Quiz" })).not.toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();
});
