/* eslint-disable testing-library/no-node-access -- the page has controls with no label or role */
import { fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import StudySchedulePage from "./StudySchedulePage";
import api from "../../services/api";
import { httpError, logInAs, mockApi as mockRoutes, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const algebra = { id: 1, courseName: "Linear Algebra", difficulty: "HARD", daysUntilExam: 5, plannedHoursPerDay: 3 };
const history = { id: 2, courseName: "History", difficulty: "EASY", daysUntilExam: 40, plannedHoursPerDay: 1.5 };

const schedule = (overrides = {}) => ({
  feasible: true,
  totalAvailableHours: 42,
  totalRequiredHours: 30,
  blocks: [{ dayLabel: "Monday", courseName: "Linear Algebra", priority: "HIGH", hoursAllocated: 3, daysUntilExam: 5 }],
  ...overrides,
});

// Without a saved plan the server answers with an empty body.
const mockApi = (client, routes) => mockRoutes(client, { "GET /schedule/user/7": "", ...routes });

const deleteButton = () => document.querySelector(".lucide-trash-2").closest("button");
const examDateInput = (container) => container.querySelector('input[type="date"]');

beforeEach(() => logInAs("STUDENT"));

test("lists enrolled subjects with exam countdowns and totals", async () => {
  mockApi(api, { "GET /courses/user/7": [algebra, history] });
  renderPage(<StudySchedulePage />);

  expect(await screen.findByRole("heading", { name: "Linear Algebra" })).toBeInTheDocument();
  expect(screen.getByText("Exam in 5 days")).toBeInTheDocument();
  expect(screen.getByText("Exam in 40 days")).toBeInTheDocument();
  expect(screen.getAllByText("URGENT")).toHaveLength(1);
  expect(screen.getByText("2 Courses")).toBeInTheDocument();
  expect(screen.getByText("4.5h")).toBeInTheDocument();
});

test("enrolling a subject sends the form and refreshes the list", async () => {
  const courses = [];
  mockApi(api, {
    "GET /courses/user/7": () => [...courses],
    "POST /courses/user/7": (body) => { courses.push({ id: 9, daysUntilExam: 30, ...body }); return {}; },
  });
  const { container } = renderPage(<StudySchedulePage />);
  await screen.findByText(/No subjects enrolled yet/);

  userEvent.type(screen.getByPlaceholderText("e.g. Linear Algebra"), "  Biology ");
  fireEvent.change(examDateInput(container), { target: { value: "2099-05-20" } });
  userEvent.click(screen.getByRole("button", { name: "Hard" }));
  userEvent.click(screen.getByRole("button", { name: "Enroll Course" }));

  expect(await screen.findByRole("heading", { name: "Biology" })).toBeInTheDocument();
  expect(screen.getByText("Subject added successfully!")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/courses/user/7", {
    courseName: "Biology",
    examDate: "2099-05-20",
    difficulty: "HARD",
    plannedHoursPerDay: 2,
  });
  expect(screen.getByPlaceholderText("e.g. Linear Algebra")).toHaveValue("");
});

test("the form asks for a name and a date before sending anything", async () => {
  mockApi(api, { "GET /courses/user/7": [] });
  renderPage(<StudySchedulePage />);
  await screen.findByText(/No subjects enrolled yet/);

  userEvent.click(screen.getByRole("button", { name: "Enroll Course" }));
  expect(screen.getByText("Subject name is required.")).toBeInTheDocument();

  userEvent.type(screen.getByPlaceholderText("e.g. Linear Algebra"), "Biology");
  userEvent.click(screen.getByRole("button", { name: "Enroll Course" }));
  expect(screen.getByText("Exam date is required.")).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();
});

test("a rejected enrolment shows the server's reason and keeps the form", async () => {
  mockApi(api, {
    "GET /courses/user/7": [],
    "POST /courses/user/7": httpError(400, { message: "Already enrolled in Biology" }),
  });
  const { container } = renderPage(<StudySchedulePage />);
  await screen.findByText(/No subjects enrolled yet/);

  userEvent.type(screen.getByPlaceholderText("e.g. Linear Algebra"), "Biology");
  fireEvent.change(examDateInput(container), { target: { value: "2099-05-20" } });
  userEvent.click(screen.getByRole("button", { name: "Enroll Course" }));

  expect(await screen.findByText("Already enrolled in Biology")).toBeInTheDocument();
  expect(screen.getByPlaceholderText("e.g. Linear Algebra")).toHaveValue("Biology");
});

test("generating sends the available hours and draws the blocks", async () => {
  mockApi(api, {
    "GET /courses/user/7": [algebra],
    "POST /schedule/user/7/generate": schedule(),
  });
  renderPage(<StudySchedulePage />);
  await screen.findByRole("heading", { name: "Linear Algebra" });
  expect(screen.getByText(/No schedule generated yet/)).toBeInTheDocument();

  // Sliders in page order: planned hours per day, then available hours per day.
  fireEvent.change(screen.getAllByRole("slider")[1], { target: { value: "8" } });
  userEvent.click(screen.getByRole("button", { name: "GENERATE SCHEDULE" }));

  expect(await screen.findByText("3h · 5d left")).toBeInTheDocument();
  expect(screen.getByText("Schedule is feasible")).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/schedule/user/7/generate", { availableHoursPerDay: 8 });
});

test("warns and suggests changes when the hours do not fit", async () => {
  mockApi(api, {
    "GET /courses/user/7": [algebra],
    "POST /schedule/user/7/generate": schedule({
      feasible: false,
      totalAvailableHours: 7,
      warningMessage: "You are short by 23 hours",
      suggestions: ["Study 4 hours a day"],
    }),
  });
  renderPage(<StudySchedulePage />);
  await screen.findByRole("heading", { name: "Linear Algebra" });

  userEvent.click(screen.getByRole("button", { name: "GENERATE SCHEDULE" }));

  expect(await screen.findByText("You are short by 23 hours")).toBeInTheDocument();
  expect(screen.getByText("Study 4 hours a day")).toBeInTheDocument();
  expect(screen.getByText("Insufficient hours")).toBeInTheDocument();
});

test("deleting a subject removes it and disables generating when none are left", async () => {
  mockApi(api, { "GET /courses/user/7": [algebra], "DELETE /courses/user/7/1": {} });
  renderPage(<StudySchedulePage />);
  const heading = await screen.findByRole("heading", { name: "Linear Algebra" });

  userEvent.click(deleteButton());

  await waitFor(() => expect(heading).not.toBeInTheDocument());
  expect(api.delete).toHaveBeenCalledWith("/courses/user/7/1");
  expect(screen.getByText(/No subjects enrolled yet/)).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "GENERATE SCHEDULE" })).toBeDisabled();
});

test("keeps a subject when deleting it fails", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /courses/user/7": [algebra], "DELETE /courses/user/7/1": new Error("offline") });
  renderPage(<StudySchedulePage />);
  await screen.findByRole("heading", { name: "Linear Algebra" });

  userEvent.click(deleteButton());

  await waitFor(() => expect(console.error).toHaveBeenCalled());
  expect(screen.getByRole("heading", { name: "Linear Algebra" })).toBeInTheDocument();
});

test("shows the saved plan after a reload", async () => {
  mockApi(api, { "GET /courses/user/7": [algebra], "GET /schedule/user/7": schedule({ behind: [] }) });
  renderPage(<StudySchedulePage />);

  expect(await screen.findByText("3h · 5d left")).toBeInTheDocument();
  expect(screen.queryByText(/behind your plan/)).not.toBeInTheDocument();
});

test("deleting a planned subject loads the plan without it", async () => {
  const plans = [schedule(), schedule({ blocks: [] })];
  mockApi(api, {
    "GET /courses/user/7": [algebra, history],
    "GET /schedule/user/7": () => plans.shift(),
    "DELETE /courses/user/7/1": {},
  });
  renderPage(<StudySchedulePage />);
  const block = await screen.findByText("3h · 5d left");
  await screen.findByRole("heading", { name: "Linear Algebra" });

  userEvent.click(deleteButton());

  await waitFor(() => expect(block).not.toBeInTheDocument());
});

describe("falling behind", () => {
  const behindPlan = schedule({
    availableHoursPerDay: 4,
    catchUpHoursPerDay: 4.5,
    behind: [{ courseName: "Linear Algebra", missedHours: 2.5 }, { courseName: "History", missedHours: 1 }],
  });

  async function openPage(answer) {
    mockApi(api, {
      "GET /courses/user/7": [algebra, history],
      "GET /schedule/user/7": behindPlan,
      "POST /schedule/user/7/reschedule": answer,
    });
    renderPage(<StudySchedulePage />);
    await screen.findByRole("heading", { name: "You are 3.5 hours behind your plan" });
  }

  test("shows what was missed and plans it again with more hours", async () => {
    await openPage(schedule({ behind: [], unplannedHours: 0 }));
    expect(screen.getByText(/Linear Algebra: 2.5h · History: 1h/)).toBeInTheDocument();

    userEvent.click(screen.getByRole("button", { name: "Catch up with 4.5h a day" }));

    expect(await screen.findByText("Your week is planned again, including the hours you missed.")).toBeInTheDocument();
    expect(api.post).toHaveBeenCalledWith("/schedule/user/7/reschedule", { availableHoursPerDay: 4.5 });
    expect(screen.queryByText(/behind your plan/)).not.toBeInTheDocument();
  });

  test("can keep the hours, and says what did not fit", async () => {
    await openPage(schedule({ behind: [], unplannedHours: 1.5 }));

    userEvent.click(screen.getByRole("button", { name: /Keep 4h a day/ }));

    expect(await screen.findByText(/1.5h did not fit before the exams/)).toBeInTheDocument();
    expect(api.post).toHaveBeenCalledWith("/schedule/user/7/reschedule", { availableHoursPerDay: 4 });
  });

  test("keeps the plan when rescheduling fails", async () => {
    jest.spyOn(console, "error").mockImplementation(() => {});
    await openPage(httpError(500));

    userEvent.click(screen.getByRole("button", { name: /Catch up/ }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Could not reschedule");
    expect(screen.getByText("3h · 5d left")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Catch up/ })).toBeEnabled();
  });
});
