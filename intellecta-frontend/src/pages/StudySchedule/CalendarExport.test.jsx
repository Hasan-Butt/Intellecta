import { fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import StudySchedulePage from "./StudySchedulePage";
import api from "../../services/api";
import { downloadCalendar } from "../../utils/calendar";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("../../utils/calendar", () => ({
  ...jest.requireActual("../../utils/calendar"),
  downloadCalendar: jest.fn(),
}));

const course = { id: 1, subjectId: 4, courseName: "Algebra", examDate: "2099-05-20", difficulty: "HARD", daysUntilExam: 5, plannedHoursPerDay: 3 };
const exam = { id: 9, subjectId: 4, subjectName: "Algebra", name: "Midterm", examDate: "2099-04-10" };
const schedule = {
  feasible: true, totalAvailableHours: 42, totalRequiredHours: 30,
  blocks: [{ date: "2099-04-01", dayLabel: "Wed", courseName: "Algebra", priority: "HIGH", hoursAllocated: 2, daysUntilExam: 5 }],
};
const exportButton = () => screen.findByRole("button", { name: "Export calendar" });

beforeEach(() => {
  logInAs("STUDENT");
  downloadCalendar.mockClear();
});

test("exports upcoming exams, and study blocks once a schedule exists", async () => {
  mockApi(api, {
    "GET /courses/user/7": [course],
    "GET /exams/subject/4": [exam],
    "POST /schedule/user/7/generate": schedule,
  });
  renderPage(<StudySchedulePage />);

  userEvent.click(await exportButton());
  await waitFor(() => expect(downloadCalendar).toHaveBeenCalledTimes(1));
  expect(downloadCalendar.mock.calls[0][0]).toContain("SUMMARY:Algebra: Midterm");
  expect(downloadCalendar.mock.calls[0][0]).not.toContain("Study Algebra");

  userEvent.click(screen.getByRole("button", { name: /generate schedule/i }));
  fireEvent.change(await screen.findByLabelText("Start studying at"), { target: { value: "09:15" } });
  userEvent.click(await exportButton());
  await waitFor(() => expect(downloadCalendar).toHaveBeenCalledTimes(2));
  expect(downloadCalendar.mock.calls[1][0]).toContain("DTSTART:20990401T091500");
});

test("says so instead of downloading an incomplete or empty calendar", async () => {
  let exams = httpError(500);
  mockApi(api, {
    "GET /courses/user/7": [{ ...course, examDate: null }],
    "GET /exams/subject/4": () => exams,
  });
  jest.spyOn(console, "error").mockImplementation(() => {});
  renderPage(<StudySchedulePage />);

  userEvent.click(await exportButton());
  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load your exams");

  exams = [];
  userEvent.click(await exportButton());
  await waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("no upcoming exams"));
  expect(downloadCalendar).not.toHaveBeenCalled();
});
