import { screen } from "@testing-library/react";
import AppRoutes from "./AppRoutes";
import api from "./services/api";
import { httpError, mockApi, renderPage } from "./test-utils/renderPage";

jest.mock("./services/api");

// Every page is replaced by its name: this file is about which page a URL opens and for whom.
jest.mock("./pages/HomePage", () => () => "HomePage");
jest.mock("./pages/Auth/Login", () => () => "Auth/Login");
jest.mock("./pages/Auth/Register", () => () => "Auth/Register");
jest.mock("./pages/Admin/AdminDashboard", () => () => "Admin/AdminDashboard");
jest.mock("./pages/Notes/Notespage", () => () => "Notes/Notespage");
jest.mock("./pages/Admin/Users", () => () => "Admin/Users");
jest.mock("./pages/Admin/Content.jsx", () => () => "Admin/Content");
jest.mock("./pages/Admin/Analytics.jsx", () => () => "Admin/Analytics");
jest.mock("./pages/Admin/PerformanceTrends.jsx", () => () => "Admin/PerformanceTrends");
jest.mock("./pages/StudentDashboard/Dashboard", () => () => "StudentDashboard/Dashboard");
jest.mock("./pages/LightReview/LightReview", () => () => "LightReview/LightReview");
jest.mock("./pages/Admin/CreateQuiz.jsx", () => () => "Admin/CreateQuiz");
jest.mock("./pages/Admin/ManageQuizzes.jsx", () => () => "Admin/ManageQuizzes");
jest.mock("./pages/Quiz/QuizList", () => () => "Quiz/QuizList");
jest.mock("./pages/Quiz/AttemptQuiz", () => () => "Quiz/AttemptQuiz");
jest.mock("./pages/Quiz/Result", () => () => "Quiz/Result");
jest.mock("./pages/PracticeQuiz/PracticeQuizzesPage", () => () => "PracticeQuiz/PracticeQuizzesPage");
jest.mock("./pages/Leaderboard/leaderboard", () => () => "Leaderboard/leaderboard");
jest.mock("./pages/Leaderboard/peerComparison", () => () => "Leaderboard/peerComparison");
jest.mock("./pages/DistractionLog/distraction", () => () => "DistractionLog/distraction");
jest.mock("./pages/DistractionLog/focus", () => () => "DistractionLog/focus");
jest.mock("./pages/CoverageTracker/CoverageTrackerPage", () => () => "CoverageTracker/CoverageTrackerPage");
jest.mock("./pages/SubjectFolder/SubjectFolderpage", () => () => "SubjectFolder/SubjectFolderpage");
jest.mock("./pages/FocusSession/Session", () => () => "FocusSession/Session");
jest.mock("./pages/StudySchedule/StudySchedulePage", () => () => "StudySchedule/StudySchedulePage");
jest.mock("./pages/Admin/RewardsPage", () => () => "Admin/RewardsPage");
jest.mock("./pages/StudentAchievements/AchievementsPage", () => () => "StudentAchievements/AchievementsPage");
jest.mock("./pages/Lectures/AdminLecturesPage", () => () => "Lectures/AdminLecturesPage");
jest.mock("./pages/Lectures/StudentLecturesPage", () => () => "Lectures/StudentLecturesPage");
jest.mock("./pages/Settings/SettingsPage", () => () => "Settings/SettingsPage");
jest.mock("./pages/Settings/ClassroomCallback", () => () => "Settings/ClassroomCallback");

const publicPages = [
  ["/", "HomePage"],
  ["/login", "Auth/Login"],
  ["/signup", "Auth/Register"],
];

const studentPages = [
  ["/studentDashboard", "StudentDashboard/Dashboard"],
  ["/notes", "Notes/Notespage"],
  ["/quiz", "Quiz/QuizList"],
  ["/AttemptQuiz", "Quiz/AttemptQuiz"],
  ["/practice-quizzes", "PracticeQuiz/PracticeQuizzesPage"],
  ["/Result", "Quiz/Result"],
  ["/results", "Quiz/Result"],
  ["/leaderboard", "Leaderboard/leaderboard"],
  ["/peers", "Leaderboard/peerComparison"],
  ["/distractions", "DistractionLog/distraction"],
  ["/focusSession", "DistractionLog/focus"],
  ["/folders", "SubjectFolder/SubjectFolderpage"],
  ["/coverage", "CoverageTracker/CoverageTrackerPage"],
  ["/focus", "FocusSession/Session"],
  ["/schedule", "StudySchedule/StudySchedulePage"],
  ["/light-review", "LightReview/LightReview"],
  ["/achievements", "StudentAchievements/AchievementsPage"],
  ["/lectures", "Lectures/StudentLecturesPage"],
  ["/settings", "Settings/SettingsPage"],
  ["/classroom/callback", "Settings/ClassroomCallback"],
];

const adminPages = [
  ["/dashboard", "Admin/AdminDashboard"],
  ["/users", "Admin/Users"],
  ["/content", "Admin/Content"],
  ["/analytics", "Admin/Analytics"],
  ["/trends", "Admin/PerformanceTrends"],
  ["/create-quiz", "Admin/CreateQuiz"],
  ["/quiz-submissions", "Admin/ManageQuizzes"],
  ["/admin-lectures", "Lectures/AdminLecturesPage"],
  ["/rewards", "Admin/RewardsPage"],
];

const { location } = window;

function visit(route, user) {
  mockApi(api, { "GET /auth/me": user ?? httpError(401), "POST /auth/logout": {} });
  renderPage(<AppRoutes />, { route });
}

const student = { userId: 7, role: "STUDENT" };
const admin = { userId: 1, role: "ADMIN" };

beforeEach(() => {
  delete window.location;
  window.location = { href: "/" };
});

afterEach(() => { window.location = location; });

test.each(publicPages)("%s is public", (route, page) => {
  visit(route);

  expect(screen.getByText(page)).toBeInTheDocument();
  expect(api.get).not.toHaveBeenCalled();
});

test.each(studentPages)("%s opens for a student", async (route, page) => {
  visit(route, student);

  expect(await screen.findByText(page)).toBeInTheDocument();
});

test.each(adminPages)("%s opens for an admin", async (route, page) => {
  visit(route, admin);

  expect(await screen.findByText(page)).toBeInTheDocument();
});

test.each(adminPages)("%s sends a student to the student dashboard", async (route) => {
  visit(route, student);

  expect(await screen.findByText("StudentDashboard/Dashboard")).toBeInTheDocument();
});

test.each(studentPages)("%s sends an admin to the admin dashboard", async (route) => {
  visit(route, admin);

  expect(await screen.findByText("Admin/AdminDashboard")).toBeInTheDocument();
});

test.each(["/notes", "/dashboard"])("%s sends a signed-out visitor to the login page", async (route) => {
  visit(route);

  expect(await screen.findByText("Auth/Login")).toBeInTheDocument();
});

test("an unknown address shows the 404 page with a way home", () => {
  visit("/no-such-page");

  expect(screen.getByRole("heading", { name: "Page Not Found" })).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Return Home" })).toHaveAttribute("href", "/");
});
