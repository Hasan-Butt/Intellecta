import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import Result from "./Result";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const graded = {
  id: 80, graded: true, totalMarks: 3, xpGained: 15, endTime: "2026-01-10T12:00:00",
  quiz: { topic: "Algebra", category: "Mathematics", questions: [{ maxMarks: 1 }, { maxMarks: 1 }, { maxMarks: 2 }] },
};
const pending = { id: 81, graded: false, score: 1, endTime: "2026-01-11T12:00:00", quiz: { topic: "Genetics", category: "Biology", questions: [] } };

const objective = (id, text, selectedOptionIndex, isCorrect) => ({
  id, type: "OBJECTIVE", text, options: ["Yes", "No"], correctOptionIndex: 0, selectedOptionIndex, isCorrect,
});
const gradedDetail = {
  graded: true, totalMarks: 3, maxMarks: 4,
  questions: [
    objective(1, "Is 2 even?", 0, true),
    objective(2, "Is 3 odd?", 1, false),
    objective(3, "Is 4 even?", null, false),
    { id: 4, type: "DESCRIPTIVE", text: "Define a ring.", studentAnswer: "Two operations", awardedMarks: 2, maxMarks: 2, modelAnswer: "A set with + and x" },
  ],
};

const routes = (overrides = {}) => ({ "GET /quizzes/attempts/user/7": [graded, pending], ...overrides });

function renderResults() {
  return renderPage(
    <Routes>
      <Route path="/results" element={<Result />} />
      <Route path="/quiz" element={<p>Quiz list</p>} />
    </Routes>,
    { route: "/results" }
  );
}

beforeEach(() => logInAs());

test("lists graded attempts with their score and pending ones without", async () => {
  mockApi(api, routes());
  renderResults();

  const algebra = await screen.findByRole("button", { name: /Algebra/ });
  expect(algebra).toHaveTextContent("3/4");
  expect(algebra).toHaveTextContent("+15 XP");
  expect(algebra).toHaveTextContent("Completed");
  const genetics = screen.getByRole("button", { name: /Genetics/ });
  expect(genetics).toHaveTextContent("Pending Review");
  expect(genetics).not.toHaveTextContent("XP");
});

test("a graded attempt opens to its grade and question breakdown", async () => {
  mockApi(api, routes({ "GET /quizzes/submissions/80": gradedDetail }));
  renderResults();

  userEvent.click(await screen.findByRole("button", { name: /Algebra/ }));

  expect(await screen.findByText("You scored 3 / 4")).toBeInTheDocument();
  expect(screen.getByText("75%")).toBeInTheDocument();
  expect(screen.getByText("Grade B")).toBeInTheDocument();
  expect(screen.getByText("Correct")).toBeInTheDocument();
  expect(screen.getByText("Incorrect")).toBeInTheDocument();
  expect(screen.getByText("Skipped")).toBeInTheDocument();
  expect(screen.getByText("2/2 marks")).toBeInTheDocument();
  expect(screen.getByText("A set with + and x")).toBeInTheDocument();
});

test("an ungraded attempt shows the answers but no verdict", async () => {
  mockApi(api, routes({
    "GET /quizzes/submissions/81": {
      graded: false, maxMarks: 6,
      questions: [
        { ...objective(1, "Is DNA a protein?", 1, null), correctOptionIndex: null },
        { id: 2, type: "DESCRIPTIVE", text: "Define a gene.", studentAnswer: "A DNA segment", maxMarks: 5, awardedMarks: null },
      ],
    },
  }));
  renderResults();

  userEvent.click(await screen.findByRole("button", { name: /Genetics/ }));

  expect(await screen.findByText(/Pending review/)).toBeInTheDocument();
  expect(screen.getAllByText("Awaiting review")).toHaveLength(2);
  expect(screen.getByText("A DNA segment")).toBeInTheDocument();
  expect(screen.queryByText(/^Grade/)).not.toBeInTheDocument();
  expect(screen.queryByText("Incorrect")).not.toBeInTheDocument();
});

test("Back to Results returns to the list, Back to Quizzes leaves it", async () => {
  mockApi(api, routes({ "GET /quizzes/submissions/80": gradedDetail }));
  renderResults();
  userEvent.click(await screen.findByRole("button", { name: /Algebra/ }));
  await screen.findByText("You scored 3 / 4");

  userEvent.click(screen.getByRole("button", { name: "Back to Results" }));
  expect(screen.getByRole("button", { name: /Genetics/ })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Back to Quizzes" }));
  expect(screen.getByText("Quiz list")).toBeInTheDocument();
});

test("says so when nothing has been attempted", async () => {
  mockApi(api, routes({ "GET /quizzes/attempts/user/7": [] }));
  renderResults();

  expect(await screen.findByRole("heading", { name: "No Results Yet" })).toBeInTheDocument();
});

test("the page survives a failed load", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /quizzes/attempts/user/7": httpError(500) }));
  renderResults();

  expect(await screen.findByRole("heading", { name: "No Results Yet" })).toBeInTheDocument();
  expect(logged).toHaveBeenCalledWith("Error fetching attempts:", expect.any(Error));
});

test("a breakdown that fails to load can be left again", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /quizzes/submissions/80": httpError(500) }));
  renderResults();
  userEvent.click(await screen.findByRole("button", { name: /Algebra/ }));
  await waitFor(() => expect(logged).toHaveBeenCalledWith("Error fetching result detail:", expect.any(Error)));

  userEvent.click(screen.getByRole("button", { name: "Back to Results" }));

  expect(screen.getByRole("button", { name: /Algebra/ })).toBeInTheDocument();
});
