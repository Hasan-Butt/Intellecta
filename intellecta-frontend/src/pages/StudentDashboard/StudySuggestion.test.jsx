import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import StudySuggestion from "./StudySuggestion";
import api from "../../services/api";
import { httpError, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const vectors = {
  id: 4, title: "Vectors", subjectName: "Algebra", review: false,
  reasons: ["Algebra Midterm is tomorrow.", "You have not started this topic yet."],
};

const renderSuggestion = () =>
  renderPage(
    <Routes>
      <Route path="/" element={<StudySuggestion />} />
      <Route path="/focus" element={<p>focus page</p>} />
      <Route path="/light-review" element={<p>review page</p>} />
    </Routes>
  );
const ask = () => userEvent.click(screen.getByRole("button", { name: "What should I study now?" }));

test("suggests a topic only when asked, with the reasons, and leads to a focus session", async () => {
  mockApi(api, { "GET /study-suggestion": { topic: vectors, message: null } });
  renderSuggestion();
  expect(api.get).not.toHaveBeenCalled();

  ask();

  expect(await screen.findByRole("heading", { name: "Vectors" })).toBeInTheDocument();
  expect(screen.getAllByRole("listitem").map((item) => item.textContent)).toEqual(vectors.reasons);
  userEvent.click(screen.getByRole("button", { name: "Start a focus session" }));
  expect(screen.getByText("focus page")).toBeInTheDocument();
});

test("a topic that needs reviewing leads to Light Review", async () => {
  mockApi(api, { "GET /study-suggestion": { topic: { ...vectors, review: true }, message: null } });
  renderSuggestion();
  ask();

  userEvent.click(await screen.findByRole("button", { name: "Review it now" }));
  expect(screen.getByText("review page")).toBeInTheDocument();
});

test("explains when there is nothing to suggest", async () => {
  mockApi(api, { "GET /study-suggestion": { topic: null, message: "Add topics in the coverage tracker." } });
  renderSuggestion();
  ask();

  expect(await screen.findByText("Add topics in the coverage tracker.")).toBeInTheDocument();
});

test("a failed request can be tried again", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  let answer = httpError(500);
  mockApi(api, { "GET /study-suggestion": () => answer });
  renderSuggestion();
  ask();
  expect(await screen.findByText("Could not get a suggestion. Please try again.")).toBeInTheDocument();

  answer = { topic: vectors, message: null };
  ask();
  expect(await screen.findByRole("heading", { name: "Vectors" })).toBeInTheDocument();
  expect(screen.queryByText(/Could not get a suggestion/)).not.toBeInTheDocument();
});
