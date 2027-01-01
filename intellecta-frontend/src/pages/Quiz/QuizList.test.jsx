import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes, useLocation } from "react-router-dom";
import QuizList from "./QuizList";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const quiz = (id, topic, category, extra = {}) => ({
  id, topic, category, description: `${topic} basics`, difficulty: "Beginner", timeLimit: 15,
  questions: [{ id: 1 }, { id: 2 }], attempted: false, ...extra,
});

const quizzes = [quiz(4, "Genetics", "Biology", { timeLimit: 1 }), quiz(5, "Algebra", "Mathematics")];

function AttemptProbe() {
  return <p>Attempting {useLocation().search}</p>;
}

function renderQuizList() {
  return renderPage(
    <Routes>
      <Route path="/quiz" element={<QuizList />} />
      <Route path="/AttemptQuiz" element={<AttemptProbe />} />
    </Routes>,
    { route: "/quiz" }
  );
}

beforeEach(() => logInAs("STUDENT"));

test("lists the quizzes that have not been attempted yet", async () => {
  mockApi(api, { "GET /quizzes": [...quizzes, quiz(6, "Optics", "Physics", { attempted: true })] });
  renderQuizList();

  await screen.findByRole("heading", { name: "Genetics" });
  const [genetics] = screen.getAllByRole("article");
  expect(within(genetics).getByText("1 Min")).toBeInTheDocument();
  expect(within(genetics).getByText("2 Qs")).toBeInTheDocument();
  expect(screen.getByText("15 Mins")).toBeInTheDocument();
  expect(screen.queryByText("Optics")).not.toBeInTheDocument();
  expect(api.get).toHaveBeenCalledWith("/quizzes?userId=7");
});

test("search matches topic or category, whatever the case", async () => {
  mockApi(api, { "GET /quizzes": quizzes });
  renderQuizList();
  await screen.findByRole("heading", { name: "Genetics" });
  const search = screen.getByPlaceholderText("Search for subjects...");

  userEvent.type(search, "MATHEM");
  expect(screen.getByRole("heading", { name: "Algebra" })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Genetics" })).not.toBeInTheDocument();

  userEvent.clear(search);
  userEvent.type(search, "history");
  expect(screen.getByRole("heading", { name: "No Quizzes Found" })).toBeInTheDocument();
});

test("Start Quiz opens the chosen quiz", async () => {
  mockApi(api, { "GET /quizzes": quizzes });
  renderQuizList();
  await screen.findByRole("heading", { name: "Algebra" });
  const algebra = screen.getAllByRole("article")[1];

  userEvent.click(within(algebra).getByRole("button", { name: "Start Quiz" }));

  expect(screen.getByText("Attempting ?id=5")).toBeInTheDocument();
});

test("Start Latest Quiz opens the first available quiz", async () => {
  mockApi(api, { "GET /quizzes": [quiz(3, "Old", "Physics", { attempted: true }), ...quizzes] });
  renderQuizList();

  userEvent.click(await screen.findByRole("button", { name: "Start Latest Quiz" }));

  expect(screen.getByText("Attempting ?id=4")).toBeInTheDocument();
});

test("says so when there are no quizzes left", async () => {
  mockApi(api, { "GET /quizzes": [] });
  renderQuizList();

  expect(await screen.findByRole("heading", { name: "No Quizzes Found" })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Start Latest Quiz" })).toBeDisabled();
});

test("a failed load stops the spinner and offers a refresh", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /quizzes": httpError(500) });
  renderQuizList();

  expect(await screen.findByRole("button", { name: "Refresh Page" })).toBeInTheDocument();
  await waitFor(() => expect(screen.queryByText("Synchronizing Assessments...")).not.toBeInTheDocument());
  expect(logged).toHaveBeenCalled();
});
