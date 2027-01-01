import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import Swal from "sweetalert2";
import CreateQuiz from "./CreateQuiz";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";
import { uploadFile } from "../../utils/uploadthing";

jest.mock("../../services/api");
jest.mock("../../utils/uploadthing");
jest.mock("sweetalert2", () => ({ fire: jest.fn() })); // the real module injects a stylesheet that slows every role query

const routes = (overrides = {}) => ({
  "GET /content/categories": [{ id: 3, name: "Psychology" }, { id: 4, name: "Databases" }],
  "GET /content/categories/3/topics": [{ id: 30, name: "Memory" }],
  "POST /quizzes": {},
  ...overrides,
});

function renderCreateQuiz() {
  return renderPage(
    <Routes>
      <Route path="/create-quiz" element={<CreateQuiz />} />
      <Route path="/content" element={<p>Content page</p>} />
    </Routes>,
    { route: "/create-quiz" }
  );
}

const next = () => userEvent.click(screen.getByRole("button", { name: "Next Step" }));
const publish = () => userEvent.click(screen.getByRole("button", { name: "Publish Quiz" }));
const alerted = (fields) => waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining(fields)));

async function goToQuestions() {
  next();
  const [category, topic] = screen.getAllByRole("combobox");
  await screen.findByRole("option", { name: "Psychology" });
  userEvent.selectOptions(category, "Psychology");
  await screen.findByRole("option", { name: "Memory" });
  userEvent.selectOptions(topic, "Memory");
  userEvent.paste(screen.getByPlaceholderText(/Provide a brief overview/), "Recall and forgetting");
  userEvent.click(screen.getByRole("button", { name: "Expert" }));
  next();
}

function fillQuestion(text, options) {
  userEvent.paste(screen.getByPlaceholderText("Type your question here..."), text);
  options.forEach((option, i) => userEvent.paste(screen.getByPlaceholderText(`Option ${i + 1}`), option));
}

beforeEach(() => {
  logInAs("ADMIN");
  Swal.fire.mockResolvedValue({ isConfirmed: true });
});

test("builds a quiz in three steps and publishes it", async () => {
  mockApi(api, routes());
  renderCreateQuiz();
  await goToQuestions();
  fillQuestion("How many items fit in memory?", ["1", "7", "70", "700"]);
  // unnamed buttons: remove question, then one "correct answer" marker per option
  userEvent.click(screen.getAllByRole("button", { name: "" })[2]);

  publish();

  expect(await screen.findByText("Content page")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/quizzes", {
    category: "Psychology", topic: "Memory", description: "Recall and forgetting", difficulty: "Expert", timeLimit: 30,
    imageUrl: expect.stringMatching(/^https:/),
    questions: [{
      text: "How many items fit in memory?", options: ["1", "7", "70", "700"], correctOptionIndex: 1,
      questionType: "OBJECTIVE", maxMarks: 1, modelAnswer: "",
    }],
  });
});

test("a descriptive question needs marks and a model answer instead of options", async () => {
  mockApi(api, routes());
  renderCreateQuiz();
  await goToQuestions();
  userEvent.paste(screen.getByPlaceholderText("Type your question here..."), "Explain forgetting.");
  userEvent.click(screen.getByRole("button", { name: "Descriptive" }));
  expect(screen.queryByPlaceholderText("Option 1")).not.toBeInTheDocument();
  userEvent.type(screen.getByRole("spinbutton"), "{selectall}5");
  userEvent.paste(screen.getByPlaceholderText(/Provide the expected answer/), "Decay");

  publish();

  expect(await screen.findByText("Content page")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/quizzes", expect.objectContaining({
    questions: [expect.objectContaining({ questionType: "DESCRIPTIVE", maxMarks: 5, modelAnswer: "Decay" })],
  }));
});

test("the details step cannot be skipped", async () => {
  mockApi(api, routes());
  renderCreateQuiz();
  next();
  await screen.findByRole("option", { name: "Psychology" });
  expect(screen.getByRole("option", { name: "Select Category First" })).toBeInTheDocument();

  next();

  await alerted({ title: "Incomplete Details", html: expect.stringMatching(/Category.*Topic.*Description/) });
  expect(screen.getByRole("heading", { name: "Quiz Details" })).toBeInTheDocument();
});

test("incomplete and duplicate options are refused", async () => {
  mockApi(api, routes());
  renderCreateQuiz();
  await goToQuestions();

  fillQuestion("Pick one", ["a", "b", "b"]);
  publish();
  await alerted({ title: "Incomplete Question", html: "Question 1 is missing the following: <b>Option 4</b>." });

  userEvent.paste(screen.getByPlaceholderText("Option 4"), "d");
  publish();
  await alerted({ title: "Duplicate Options" });
  expect(api.post).not.toHaveBeenCalled();
});

test("questions can be added and removed, but one always remains", async () => {
  mockApi(api, routes());
  renderCreateQuiz();
  await goToQuestions();
  const questions = () => screen.getAllByPlaceholderText("Type your question here...");
  const removeFirst = () => userEvent.click(screen.getAllByRole("button", { name: "" })[0]);

  userEvent.paste(questions()[0], "First");
  userEvent.click(screen.getByRole("button", { name: "Append New Question" }));
  userEvent.paste(questions()[1], "Second");
  removeFirst();
  expect(questions().map((input) => input.value)).toEqual(["Second"]);

  removeFirst();
  expect(questions()).toHaveLength(1);
});

test("an uploaded picture becomes the cover", async () => {
  uploadFile.mockResolvedValue("https://cdn.test/cover.png");
  mockApi(api, routes());
  const { container } = renderCreateQuiz();
  const file = new File(["x"], "cover.png", { type: "image/png" });

  // The file input has neither a role nor a linked label.
  // eslint-disable-next-line testing-library/no-container, testing-library/no-node-access
  userEvent.upload(container.querySelector('input[type="file"]'), file);

  expect(await screen.findByDisplayValue("https://cdn.test/cover.png")).toBeInTheDocument();
  expect(uploadFile).toHaveBeenCalledWith(file);
  expect(screen.getByRole("img", { name: "Preview" })).toHaveAttribute("src", "https://cdn.test/cover.png");
});

test("a failed save keeps the questions so it can be retried", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "POST /quizzes": httpError(500) }));
  renderCreateQuiz();
  await goToQuestions();
  fillQuestion("Pick one", ["a", "b", "c", "d"]);

  publish();

  await alerted({ title: "Error", text: "Error creating quiz. Please try again." });
  expect(await screen.findByRole("button", { name: "Publish Quiz" })).toBeEnabled();
  expect(screen.getByPlaceholderText("Type your question here...")).toHaveValue("Pick one");
});

test("the page survives when categories cannot be loaded", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /content/categories": httpError(500) }));
  renderCreateQuiz();
  await waitFor(() => expect(logged).toHaveBeenCalledWith("Error fetching categories:", expect.any(Error)));

  next();

  expect(screen.getByRole("option", { name: "Choose a Category..." })).toBeInTheDocument();
});
