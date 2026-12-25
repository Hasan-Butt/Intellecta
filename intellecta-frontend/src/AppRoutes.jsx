import { Routes, Route } from "react-router-dom";
import HomePage from "./pages/HomePage";
import LoginPage from "./pages/Auth/Login";
import RegisterPage from "./pages/Auth/Register";
import DashboardPage from "./pages/Admin/AdminDashboard";
import NotesPage from "./pages/Notes/Notespage";
import UsersPage from "./pages/Admin/Users";
import ContentPage from "./pages/Admin/Content.jsx";
import AnalyticsPage from "./pages/Admin/Analytics.jsx";
import PerformanceTrends from "./pages/Admin/PerformanceTrends.jsx";
import StudentDashboardPage from "./pages/StudentDashboard/Dashboard";
import LightReview from "./pages/LightReview/LightReview";
import CreateQuizPage from "./pages/Admin/CreateQuiz.jsx";
import ManageQuizzes from "./pages/Admin/ManageQuizzes.jsx";
import QuizList from "./pages/Quiz/QuizList";
import AttemptQuiz from "./pages/Quiz/AttemptQuiz";
import Result from "./pages/Quiz/Result";
import PracticeQuizzesPage from "./pages/PracticeQuiz/PracticeQuizzesPage";
import Leaderboard from "./pages/Leaderboard/leaderboard";
import PeerComparison from "./pages/Leaderboard/peerComparison";
import DistractionLog from "./pages/DistractionLog/distraction";
import FocusSession from "./pages/DistractionLog/focus";
import CoverageTrackerPage from "./pages/CoverageTracker/CoverageTrackerPage";
import SubjectFolderPage from "./pages/SubjectFolder/SubjectFolderpage";
import StudySessionPage from "./pages/FocusSession/Session"
import StudySchedulePage from "./pages/StudySchedule/StudySchedulePage"
import RewardsPage from "./pages/Admin/RewardsPage";
import AchievementsPage from "./pages/StudentAchievements/AchievementsPage";
import AdminLecturesPage from "./pages/Lectures/AdminLecturesPage";
import StudentLecturesPage from "./pages/Lectures/StudentLecturesPage";
import SettingsPage from "./pages/Settings/SettingsPage";
import ClassroomCallback from "./pages/Settings/ClassroomCallback";
import ProtectedRoute from "./components/ProtectedRoute";
import Celebrations from "./components/celebrations/Celebrations";

export default function AppRoutes() {
  return (
    <Routes>
      {/* Public Routes */}
      <Route path="/" element={<HomePage />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/signup" element={<RegisterPage />} />

      {/* Protected Routes (Student Only) */}
      <Route element={<ProtectedRoute allowedRoles={["STUDENT"]} />}>
        <Route element={<Celebrations />}>
          <Route path="/studentDashboard" element={<StudentDashboardPage />} />
          <Route path="/notes" element={<NotesPage />} />
          <Route path="/quiz" element={<QuizList />} />
          <Route path="/AttemptQuiz" element={<AttemptQuiz />} />
          <Route path="/practice-quizzes" element={<PracticeQuizzesPage />} />
          <Route path="/Result" element={<Result />} />
          <Route path="/results" element={<Result />} />
          <Route path="/leaderboard" element={<Leaderboard />} />
          <Route path="/peers" element={<PeerComparison />} />
          <Route path="/distractions" element={<DistractionLog />} />
          <Route path="/focusSession" element={<FocusSession />} />
          <Route path="/folders" element={<SubjectFolderPage />} />
          <Route path="/coverage" element={<CoverageTrackerPage />} />
          <Route path="/focus" element={<StudySessionPage/>}/>
          <Route path="/schedule" element={<StudySchedulePage/>}/>
          <Route path="/light-review" element={<LightReview />} />
          <Route path="/achievements" element={<AchievementsPage />} />
          <Route path="/lectures" element={<StudentLecturesPage />} />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="/classroom/callback" element={<ClassroomCallback />} />
        </Route>
      </Route>

      {/* Protected Routes (Admin Only) */}
      <Route element={<ProtectedRoute allowedRoles={["ADMIN"]} />}>
        <Route path="/dashboard" element={<DashboardPage />} />
        <Route path="/users" element={<UsersPage />} />
        <Route path="/content" element={<ContentPage />} />
        <Route path="/analytics" element={<AnalyticsPage />} />
        <Route path="/trends" element={<PerformanceTrends />} />
        <Route path="/create-quiz" element={<CreateQuizPage />} />
        <Route path="/quiz-submissions" element={<ManageQuizzes />} />
        <Route path="/admin-lectures" element={<AdminLecturesPage />} />
        <Route path="/rewards" element={<RewardsPage />} />
      </Route>
      {/* Catch-All 404 Route */}
      <Route path="*" element={
        <div className="flex flex-col items-center justify-center min-h-screen p-4 text-center">
          <h1 className="text-6xl font-bold text-gray-800 dark:text-white mb-4">404</h1>
          <h2 className="text-2xl font-semibold text-gray-600 dark:text-gray-300 mb-6">Page Not Found</h2>
          <p className="text-gray-500 dark:text-gray-400 mb-8 max-w-md">
            The page you are looking for might have been removed, had its name changed, or is temporarily unavailable.
          </p>
          <a href="/" className="px-6 py-3 bg-blue-600 text-white rounded-lg hover:bg-blue-700 transition-colors">
            Return Home
          </a>
        </div>
      } />
    </Routes>
  );
}
