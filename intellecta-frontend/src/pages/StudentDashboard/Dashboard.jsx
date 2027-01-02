import { useState, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import { Trash2 } from "lucide-react";
import StudySuggestion from "./StudySuggestion";
import { themeColor } from "../../utils/themeColor";
import api from "../../services/api";
import { announceProgress, onProgressChanged } from "../../utils/celebrations";
import Avatar from "../../components/common/Avatar";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import "../../styles/global.css";
import Navbar from "../../components/dashboard/Navbar";
import Sidebar from "../../components/dashboard/StudentSidebar";
import { getDashboard, logDistraction } from "../../services/dashboardService";
import weeklyInsightBg from "../../assets/weekly_insight_bg.png";
import { STUDY_QUOTES } from "../../data/quotations";
import { getUserId as getUserIdFromAuth } from "../../utils/auth";

// ── Icons ─────────────────────────────────────────────────────────────────────
const PlayIcon = () => (
  <svg width="11" height="14" viewBox="0 0 11 14" fill="none">
    <path
      d="M1 1L10 7L1 13V1Z"
      fill="rgb(var(--brand-ink-570))"
      stroke="rgb(var(--brand-ink-570))"
      strokeWidth="1.5"
      strokeLinejoin="round"
    />
  </svg>
);
const TimerIcon = () => (
  <svg width="20" height="16" viewBox="0 0 20 16" fill="none">
    <circle cx="10" cy="9" r="6" stroke="currentColor" strokeWidth="1.5" />
    <path
      d="M10 3V1M7 1H13"
      stroke="currentColor"
      strokeWidth="1.5"
      strokeLinecap="round"
    />
    <path
      d="M10 6V9L12 11"
      stroke="currentColor"
      strokeWidth="1.5"
      strokeLinecap="round"
    />
  </svg>
);
const RescheduleIcon = () => (
  <svg width="14" height="14" viewBox="0 0 14 14" fill="none">
    <path
      d="M1 7C1 3.686 3.686 1 7 1C9.21 1 11.14 2.17 12.24 3.93"
      stroke="rgb(var(--brand-ink-570))"
      strokeWidth="1.5"
      strokeLinecap="round"
    />
    <path
      d="M13 7C13 10.314 10.314 13 7 13C4.79 13 2.86 11.83 1.76 10.07"
      stroke="rgb(var(--brand-ink-570))"
      strokeWidth="1.5"
      strokeLinecap="round"
    />
    <path
      d="M12 1L12.24 3.93L9.5 4"
      stroke="rgb(var(--brand-ink-570))"
      strokeWidth="1.5"
      strokeLinecap="round"
      strokeLinejoin="round"
    />
    <path
      d="M2 13L1.76 10.07L4.5 10"
      stroke="rgb(var(--brand-ink-570))"
      strokeWidth="1.5"
      strokeLinecap="round"
      strokeLinejoin="round"
    />
  </svg>
);
const AddIcon = () => (
  <svg width="12" height="12" viewBox="0 0 12 12" fill="none">
    <path
      d="M6 1V11M1 6H11"
      stroke="rgb(var(--brand-ink-570))"
      strokeWidth="1.5"
      strokeLinecap="round"
    />
  </svg>
);
const CloseIcon = () => (
  <svg width="14" height="14" viewBox="0 0 14 14" fill="none">
    <path
      d="M1 1L13 13M13 1L1 13"
      stroke="#484554"
      strokeWidth="1.5"
      strokeLinecap="round"
    />
  </svg>
);
const CheckIcon = ({ color = "white" }) => (
  <svg width="10" height="7" viewBox="0 0 10 7" fill="none">
    <path
      d="M1 3.5L3.5 6L9 1"
      stroke={color}
      strokeWidth="1.5"
      strokeLinecap="round"
      strokeLinejoin="round"
    />
  </svg>
);
const FireIcon = () => (
  <svg width="16" height="18" viewBox="0 0 16 18" fill="none">
    <path
      d="M8 1C8 1 12 5 12 9C12 11.76 10.21 14.09 7.73 14.83C8.54 13.8 9 12.46 9 11C9 8.24 7.27 5.91 5.14 4.71C5.68 6.17 5.63 7.8 4.95 9.22C4.27 7.59 3.16 6.19 2.76 4.43C1.66 6 1 7.93 1 10C1 13.87 4.13 17 8 17C11.87 17 15 13.87 15 10C15 5.5 11 2 8 1Z"
      fill="#f59e0b"
    />
  </svg>
);
const StarIcon = () => (
  <svg width="17" height="15" viewBox="0 0 17 15" fill="none">
    <path
      d="M8.5 1L10.59 5.26L15.27 5.93L11.89 9.22L12.68 13.93L8.5 11.73L4.32 13.93L5.11 9.22L1.73 5.93L6.41 5.26L8.5 1Z"
      fill="rgb(var(--brand-ink-570))"
      stroke="rgb(var(--brand-ink-570))"
      strokeWidth="1"
      strokeLinejoin="round"
    />
  </svg>
);
const LeafIcon = () => (
  <svg width="17" height="15" viewBox="0 0 17 15" fill="none">
    <path
      d="M2 13C2 13 4 7 9 5C14 3 15 1 15 1C15 1 14 8 9 10C6.5 11 4 11 2 13Z"
      fill="#22c55e"
      stroke="#22c55e"
      strokeWidth="1"
    />
    <path d="M2 13L6 9" stroke="white" strokeWidth="1" strokeLinecap="round" />
  </svg>
);

// ── Badge icon mapper ─────────────────────────────────────────────────────────
const badgeIconMap = {
  STREAK_FIRE: { icon: <FireIcon />, bg: "bg-[#ffdfa0]" },
  STAR_SCHOLAR: { icon: <StarIcon />, bg: "bg-brand-60" },
  LEAF_BALANCED: { icon: <LeafIcon />, bg: "bg-[#6bfe9c]" },
  MARATHON: { icon: <FireIcon />, bg: "bg-[#ffdfa0]" },
  EARLY_BIRD: { icon: <StarIcon />, bg: "bg-brand-60" },
};
const defaultBadges = [
  { icon: <FireIcon />, bg: "bg-[#ffdfa0]" },
  { icon: <StarIcon />, bg: "bg-brand-60" },
  { icon: <LeafIcon />, bg: "bg-[#6bfe9c]" },
];

function CircularProgress({ pct = 70, size = 80 }) {
  const r = 28;
  const circ = 2 * Math.PI * r;
  const dash = (pct / 100) * circ;
  return (
    <svg width={size} height={size} viewBox="0 0 80 80">
      <circle
        cx="40"
        cy="40"
        r={r}
        fill="none"
        stroke="var(--bg-pill)"
        strokeWidth="8"
      />
      <circle
        cx="40"
        cy="40"
        r={r}
        fill="none"
        stroke="var(--primary-accent)"
        strokeWidth="8"
        strokeDasharray={`${dash} ${circ}`}
        strokeLinecap="round"
        transform="rotate(-90 40 40)"
      />
      <text
        x="40"
        y="44"
        textAnchor="middle"
        fill="var(--text-primary)"
        fontSize="14"
        fontWeight="700"
        fontFamily="Manrope, sans-serif"
      >
        {pct}%
      </text>
    </svg>
  );
}

// ── Distraction Log (wired) ───────────────────────────────────────────────────
function DistractionLog({ summary, onLog }) {
  const [input, setInput] = useState("");

  const tags = [
    {
      label: "Social Media",
      color: "text-[#ba1a1a]",
      bg: "bg-[#fff1f0]",
      border: "border-[#ffdad6]",
    },
    {
      label: "Phone Call",
      color: "text-[#8a5100]",
      bg: "bg-[#fff8f1]",
      border: "border-[#ffdcbe]",
    },
    {
      label: "Noise",
      color: "text-[#484554]",
      bg: "bg-[#f1f3ff]",
      border: "border-[#e0e1eb]",
    },
    {
      label: "Hunger",
      color: "text-[#484554]",
      bg: "bg-[#f1f3ff]",
      border: "border-[#e0e1eb]",
    },
  ];

  const handleLog = async (reason) => {
    if (!reason.trim()) return;
    await onLog(reason);
    setInput("");
  };

  // The last seven days, today last
  const counts = summary?.dailyCounts ?? [0, 0, 0, 0, 0, 0, 0];
  const maxCount = Math.max(...counts, 1);
  const dayLetters = counts.map((_, i) => {
    const day = new Date();
    day.setDate(day.getDate() - (counts.length - 1 - i));
    return "SMTWTFS"[day.getDay()];
  });

  return (
    <div className="neu p-6 flex flex-col justify-between h-[281px] w-full">
      <div>
        <h3 className="font-bold text-[var(--text-primary)] text-sm uppercase tracking-wider mb-4">
          Distraction Log
        </h3>
        <div className="relative flex items-center mb-4">
          <input
            type="text"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={(e) => e.key === "Enter" && handleLog(input)}
            placeholder="What broke your focus?"
            className="w-full neu-inset border-none rounded-2xl py-3 pr-12 pl-4 text-xs outline-none placeholder:text-[var(--text-muted)] text-[var(--text-primary)] focus:ring-2 focus:ring-[var(--primary-accent)] transition-all"
          />
          <button
            type="button"
            aria-label="Log Distraction"
            onClick={(e) => {
              e.preventDefault();
              handleLog(input);
            }}
            className="absolute right-2 bg-[var(--primary-accent)] p-2 rounded-full hover:opacity-90 transition-all z-10 shadow-sm cursor-pointer"
          >
            <svg width="12" height="12" viewBox="0 0 12 12" fill="none">
              <path
                d="M6 1V11M1 6H11"
                stroke="var(--on-brand)"
                strokeWidth="2"
                strokeLinecap="round"
              />
            </svg>
          </button>
        </div>
        <div className="flex flex-wrap gap-2">
          {tags.map((tag, i) => (
            <button
              key={i}
              onClick={() => handleLog(tag.label)}
              className={`px-3 py-1.5 rounded-full border ${tag.bg} ${tag.border} ${tag.color} text-[10px] font-bold transition-opacity`}
            >
              {tag.label}
            </button>
          ))}
        </div>
      </div>

      <div>
        <div className="h-[1px] bg-[var(--border-subtle)] w-full mb-3" />
        <div className="flex justify-between items-center mb-3">
          <div className="flex gap-2 items-center">
            <span className="text-[#767676] text-[10px] uppercase font-bold">
              Recent:
            </span>
            <span className="text-[#484554] text-xs font-semibold">
              {summary?.mostRecentReason ?? "None logged"}
            </span>
          </div>
          <span className="text-[#767676] text-[10px]">
            {summary?.mostRecentTimeAgo ?? ""}
          </span>
        </div>
        {/* Mini bar chart — driven by API dailyCounts */}
        <div data-testid="distraction-days" className="flex items-end justify-between h-8 px-1">
          {dayLetters.map((day, i) => {
            const h = maxCount > 0 ? Math.max(2, Math.round((counts[i] / maxCount) * 24)) : 0;
            const isMax = counts[i] === Math.max(...counts) && counts[i] > 0;
            return (
              <div key={i} className="flex flex-col items-center gap-1">
                <div
                  className={`w-4 rounded-sm transition-all duration-500 ${isMax ? "bg-[var(--primary-accent)]" : "bg-[var(--bg-subtle)]"}`}
                  style={{ height: h, opacity: counts[i] === 0 ? 0.3 : 1 }}
                />
                <span className="text-[7px] text-gray-400 font-black">
                  {day}
                </span>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}

// ── Skeleton loader ───────────────────────────────────────────────────────────
function Skeleton({ className }) {
  return (
    <div className={`animate-pulse bg-gray-200 rounded-2xl ${className}`} />
  );
}

// ══════════════════════════════════════════════════════════════════════════════
export default function DashboardPage() {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [checklist, setChecklist] = useState(() => {
    const stored = localStorage.getItem("preExamChecklist");
    const initialized = localStorage.getItem("preExamChecklist_initialized");
    if (stored !== null || initialized) {
      return stored ? JSON.parse(stored) : [];
    }
    const defaults = [
      { id: 1, category: "Exam Logistics", label: "Know exam room/location", done: false },
      { id: 2, category: "Required Documents", label: "Pack student ID", done: false },
      { id: 3, category: "Personal & Health", label: "Sleep 8 hours the night before", done: false }
    ];
    localStorage.setItem("preExamChecklist", JSON.stringify(defaults));
    localStorage.setItem("preExamChecklist_initialized", "true");
    return defaults;
  });

  const [checklistToDelete, setChecklistToDelete] = useState(null);

  // Modal states
  const [showReviewModal, setShowReviewModal] = useState(false);
  const [showChecklistModal, setShowChecklistModal] = useState(false);
  const [showGoalModal, setShowGoalModal] = useState(false);
  const [newDailyGoal, setNewDailyGoal] = useState(6);
  const [submittingReview, setSubmittingReview] = useState(false);
  const [submittingGoal, setSubmittingGoal] = useState(false);

  const getUserId = () => parseInt(getUserIdFromAuth() || "0");

  const [newReviewTitle, setNewReviewTitle] = useState("");
  const [newReviewNotes, setNewReviewNotes] = useState("");

  // Form states for checklist (exam)
  const [newChecklistLabel, setNewChecklistLabel] = useState("");
  const [newChecklistCategory, setNewChecklistCategory] = useState("Exam Logistics");

  // Add item to review queue (notes flagged for review)
  async function addReviewItem({ title, content }) {
    const response = await api.post(`/notes/user/${getUserId()}`, {
      title,
      content,
      flaggedForReview: true,
    });
    return response.data;
  }

  // ── Fetch dashboard data ──────────────────────────────────────────────────
  const fetchDashboard = async () => {
    try {
      const res = await getDashboard();
      setData(res.data);
      announceProgress(); // Loading the dashboard awards any badge that is due.
    } catch (err) {
      console.error("Dashboard fetch failed:", err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchDashboard();
    return onProgressChanged(() => getDashboard().then((res) => setData(res.data)).catch(() => {}));
  }, []);

  const toggleCheck = (id) => {
    setChecklist((prev) => {
      const next = prev.map((c) => (c.id === id ? { ...c, done: !c.done } : c));
      localStorage.setItem("preExamChecklist", JSON.stringify(next));
      return next;
    });
  };

  const confirmDeleteChecklist = (id) => {
    setChecklistToDelete(id);
  };

  const handleDeleteChecklistConfirmed = () => {
    if (!checklistToDelete) return;
    setChecklist((prev) => {
      const next = prev.filter((c) => c.id !== checklistToDelete);
      localStorage.setItem("preExamChecklist", JSON.stringify(next));
      return next;
    });
    setChecklistToDelete(null);
  };

  const handleLogDistraction = async (reason) => {
    try {
      await logDistraction(reason);
      await fetchDashboard(); // refresh distraction summary
    } catch (err) {
      console.error("Failed to log distraction:", err);
    }
  };

  const handleAddReviewItem = async () => {
    if (!newReviewTitle.trim() || submittingReview) return;
    setSubmittingReview(true);
    try {
      await addReviewItem({
        title: newReviewTitle,
        content: newReviewNotes || "",
      });
      // fetchDashboard will return the real item from the backend, so
      // we don't need an optimistic entry — just refresh.
      await fetchDashboard();
      setShowReviewModal(false);
      setNewReviewTitle("");
      setNewReviewNotes("");
    } catch (err) {
      console.error("Failed to add review item:", err);
    } finally {
      setSubmittingReview(false);
    }
  };

  const handleUpdateDailyGoal = async () => {
    if (submittingGoal) return;
    setSubmittingGoal(true);
    try {
      await api.patch(`/dashboard/user/${getUserId()}/goal?hours=${newDailyGoal}`);
      await fetchDashboard();
      setShowGoalModal(false);
    } catch (err) {
      console.error("Failed to update daily goal:", err);
    } finally {
      setSubmittingGoal(false);
    }
  };

  const handleAddChecklistItem = () => {
    if (!newChecklistLabel.trim()) return;
    const newItem = {
      id: Date.now(),
      label: newChecklistLabel.trim(),
      category: newChecklistCategory,
      done: false
    };
    setChecklist(prev => {
      const next = [...prev, newItem];
      localStorage.setItem("preExamChecklist", JSON.stringify(next));
      return next;
    });
    setShowChecklistModal(false);
    setNewChecklistLabel("");
    setNewChecklistCategory("Exam Logistics");
  };

  // ── Derived values from API response ─────────────────────────────────────
  const username = data?.username ?? "Student";
  const streakDays = data?.streakDays ?? 0;
  const dailyGoalPct = data?.dailyGoalPct ?? 0;
  const todayHours = data?.todayStudyHours ?? 0;
  const dailyGoal = data?.dailyGoalHours ?? 6;
  const level = data?.level ?? 1;
  const levelTitle = data?.levelTitle ?? "Beginner";
  const currentXp = data?.currentXp ?? 0;
  const nextLevelXp = data?.nextLevelXp ?? 500;
  const xpProgressPct = data?.xpProgressPct ?? 0;
  const recentBadges = data?.recentBadges ?? [];
  const leaderboard = data?.leaderboard ?? [];
  const focusWeek = data?.focusWeek ?? [];
  const todaySchedule = data?.todaySchedule ?? [];
  
  const reviewQueue = data?.reviewQueue ?? [];

  const maxFocus = Math.max(...focusWeek.map((d) => d.focusMinutes), 1);

  // ── Calculate Weekly Insight ──
  const getWeeklyQuote = () => {
    const now = new Date();
    const start = new Date(now.getFullYear(), 0, 1);
    const diff = now - start;
    const oneWeek = 1000 * 60 * 60 * 24 * 7;
    const weekIndex = Math.floor(diff / oneWeek);
    return STUDY_QUOTES[weekIndex % STUDY_QUOTES.length];
  };
  const weeklyQuote = getWeeklyQuote();

  // Badge display — prioritized real images with rounded fill styling
  const badgeDisplay = recentBadges.length > 0
    ? recentBadges.map((badgeObj) => ({
        key: badgeObj.key,
        imageUrl: badgeObj.imageUrl,
        fallback: badgeIconMap[badgeObj.key] || defaultBadges[0],
        isPlaceholder: !badgeObj.imageUrl
      }))
    : defaultBadges.map(b => ({ ...b, isPlaceholder: true }));

  // ── Loading state ─────────────────────────────────────────────────────────
  if (loading) {
    return (
      <div className="flex-1 flex flex-col min-w-0">
        <Navbar />
        <div className="bg-[#f9f9ff] min-h-screen flex w-full">
          <Sidebar />
          <main className="flex-1 px-12 py-10 flex flex-col gap-6">
            <Skeleton className="h-24 w-2/3" />
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
              <div className="lg:col-span-7 flex flex-col gap-6">
                <Skeleton className="h-[217px]" />
                <Skeleton className="h-[380px]" />
              </div>
              <div className="lg:col-span-5 flex flex-col gap-6">
                <Skeleton className="h-[281px]" />
                <Skeleton className="h-[400px]" />
              </div>
            </div>
          </main>
        </div>
      </div>
    );
  }

  return (
    <div className="flex-1 flex flex-col min-w-0">
      <Navbar />

      <div className="bg-[var(--bg-page)] min-h-screen flex w-full flex-col md:flex-row">
        <Sidebar />

        <main className="flex-1 w-full max-w-[100vw] overflow-x-hidden">
          <div className="px-4 md:px-12 py-6 md:py-10">
            {/* ── Header / Greeting ── */}
            <div className="flex flex-col xl:flex-row xl:items-end justify-between gap-6 mb-10">
              <div className="flex flex-col gap-4 max-w-xl">
                <div>
                  <h1 className="font-['Manrope',sans-serif] font-[900] text-4xl md:text-5xl tracking-tight md:tracking-[-1.2px] text-[var(--text-primary)] leading-tight md:leading-[48px]">
                    Welcome back, {username}!
                  </h1>
                  <h1 className="font-['Manrope',sans-serif] font-[900] text-4xl md:text-5xl tracking-tight md:tracking-[-1.2px] text-[var(--primary-accent-text)] leading-tight md:leading-[48px]">
                    Ready to focus?
                  </h1>
                </div>
                <p className="font-['Inter',sans-serif] text-[var(--text-secondary)] text-base md:text-lg leading-relaxed">
                  You have completed {data?.totalSessions ?? 0} sessions and
                  earned {currentXp} XP so far. Keep it up!
                </p>
              </div>

              <div className="flex flex-row gap-3 sm:gap-6 items-stretch sm:items-center flex-wrap sm:flex-nowrap flex-shrink-0 w-full xl:w-auto">
                {/* Daily Goal card */}
                <div 
                  onClick={() => {
                    setNewDailyGoal(data?.dailyGoalHours || 6);
                    setShowGoalModal(true);
                  }}
                  className="glass-card flex gap-2 sm:gap-3 items-center px-4 sm:px-5 py-5 sm:py-7 cursor-pointer hover:scale-105 transition-all group min-w-[140px] sm:min-w-[160px] flex-1 sm:flex-none"
                >
                  <div className="scale-75 sm:scale-100 origin-left flex-shrink-0 -mr-4 sm:mr-0">
                    <CircularProgress pct={dailyGoalPct} size={80} />
                  </div>
                  <div className="flex flex-col gap-1">
                    <span className="font-['Inter',sans-serif] text-[var(--text-muted)] text-[10px] sm:text-xs tracking-[1.2px] uppercase leading-4 flex items-center gap-1">
                      Daily Goal
                      <svg width="10" height="10" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="opacity-0 group-hover:opacity-100 transition-opacity hidden sm:block">
                        <path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"></path>
                        <path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"></path>
                      </svg>
                    </span>
                    <span className="font-['Inter',sans-serif] font-bold text-[var(--text-primary)] text-sm sm:text-base leading-5 sm:leading-6">
                      {todayHours} / {dailyGoal}
                      <br />
                      hrs
                    </span>
                  </div>
                </div>

                {/* Streak card */}
                <div className="glass-card flex gap-2 sm:gap-3 items-center px-4 sm:px-5 py-5 sm:py-7 min-w-[140px] sm:min-w-[160px] flex-1 sm:flex-none">
                  <div className="w-[60px] h-[60px] sm:w-[80px] sm:h-[80px] flex items-center justify-center flex-shrink-0">
                    <div className="bg-[#ffdfa0] rounded-full w-8 h-12 sm:w-10 sm:h-14 flex items-center justify-center animate-fire scale-75 sm:scale-100">
                      <FireIcon />
                    </div>
                  </div>
                  <div className="flex flex-col gap-1 -ml-2 sm:ml-0">
                    <span className="font-['Inter',sans-serif] text-[var(--text-muted)] text-[10px] sm:text-xs tracking-[1.2px] uppercase leading-4">
                      Focus
                      <br />
                      Streak
                    </span>
                    <span className="font-['Inter',sans-serif] font-bold text-[var(--text-primary)] text-sm sm:text-base leading-5 sm:leading-6">
                      {streakDays} Days
                    </span>
                  </div>
                </div>
              </div>
            </div>

            {/* ── Grid Layout ── */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
              {/* ── Left Column ── */}
              <div className="lg:col-span-7 flex flex-col gap-6 min-w-0">
                {/* CTA Banner */}
                <div className="rounded-3xl overflow-hidden relative min-h-[217px] bg-gradient-to-br from-brand-570 to-brand-460 shadow-lg">
                  <div className="absolute w-64 h-64 rounded-full opacity-10 bg-white blur-[32px] -bottom-14 -right-14 pointer-events-none" />
                  <div className="relative z-10 p-6 sm:p-10 flex flex-col gap-6">
                    <h2 className="font-['Manrope',sans-serif] font-bold text-white text-2xl sm:text-3xl leading-8 sm:leading-9">
                      Enter the Sanctuary
                    </h2>
                    <div className="flex flex-col sm:flex-row gap-3 sm:gap-4">
                      <button 
                        onClick={() => navigate('/focus')}
                        className="flex items-center justify-center sm:justify-start gap-3 neu-btn px-6 sm:px-8 py-[15px] sm:py-[17px] font-bold text-[var(--primary-accent-text)] w-full sm:w-auto"
                      >
                        <PlayIcon /> Start Deep Work
                      </button>
                      <button 
                        onClick={() => navigate('/light-review')}
                        className="flex items-center justify-center sm:justify-start gap-3 btn-ghost-glass text-white border-white/40 px-6 sm:px-8 py-[15px] sm:py-[17px] w-full sm:w-auto"
                      >
                        <TimerIcon /> Light Review
                      </button>
                    </div>
                  </div>
                </div>

                <StudySuggestion />

                {/* ── Focus Chart — driven by API focusWeek ── */}
                <div className="neu p-5 sm:p-8 flex flex-col gap-8 sm:gap-10">
                  <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
                    <span className="font-['Inter',sans-serif] text-[var(--text-muted)] text-xs tracking-[1.2px] uppercase">
                      Focus Intensity Over Time
                    </span>
                    <div className="flex gap-4">
                      <span className="flex items-center gap-1.5 text-xs text-[var(--text-primary)] font-medium">
                        <span className="w-2 h-2 rounded-full bg-brand-570" />{" "}
                        Focus
                      </span>
                      <span className="flex items-center gap-1.5 text-xs text-[var(--text-primary)] font-medium">
                        <span className="w-2 h-2 rounded-full bg-[#ba1a1a]" />{" "}
                        Distractions
                      </span>
                    </div>
                  </div>
                  <div className="flex items-end justify-between h-[299px] gap-1">
                    {focusWeek.length > 0
                      ? focusWeek.map(
                          ({ dayLabel, focusMinutes, hadDistraction }) => {
                            const lightH = Math.round(
                              (focusMinutes / maxFocus) * 224,
                            );
                            const darkH = Math.round(
                              (focusMinutes / maxFocus) * 185,
                            );
                            return (
                              <div
                                key={dayLabel}
                                className="relative flex-1 flex flex-col items-center gap-4"
                              >
                                <div
                                  className="w-full rounded-t-2xl bg-[var(--bg-subtle)]"
                                  style={{ height: Math.max(lightH, 4) }}
                                />
                                <span className="text-[var(--text-muted)] text-[10px] uppercase font-bold">
                                  {dayLabel}
                                </span>
                                <div
                                  className="absolute bottom-[24px] left-0 right-0 rounded-t-2xl bg-[var(--primary-accent)]"
                                  style={{ height: Math.max(darkH, 4) }}
                                />
                                {hadDistraction && (
                                  <div
                                    className="absolute w-3 h-3 rounded-full bg-[#ba1a1a] border-2 border-[var(--bg-surface)]"
                                    style={{ bottom: Math.max(darkH, 4) + 28 }}
                                  />
                                )}
                              </div>
                            );
                          },
                        )
                      : // Empty state — show flat bars with day labels
                        ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"].map(
                          (day) => (
                            <div
                              key={day}
                              className="relative flex-1 flex flex-col items-center gap-4"
                            >
                              <div
                                className="w-full rounded-t-2xl bg-[var(--bg-subtle)]"
                                style={{ height: 4 }}
                              />
                              <span className="text-[var(--text-muted)] text-[10px] uppercase font-bold">
                                {day}
                              </span>
                            </div>
                          ),
                        )}
                  </div>
                </div>

                {/* ── Review Queue + Checklist ── */}
                <div className="flex flex-col xl:flex-row gap-6">
                  {/* Review Queue — from API (read-only display) */}
                  <div className="neu p-6 flex flex-col gap-4 flex-1">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <span className="text-[var(--text-muted)] text-xs tracking-[1.2px] uppercase font-bold">
                          Review Queue
                        </span>
                        {reviewQueue.length > 0 && (
                          <span className="bg-[var(--primary-badge-bg)] text-[var(--primary-badge-text)] text-[9px] font-black px-2 py-0.5 rounded-full">
                            {reviewQueue.length}
                          </span>
                        )}
                      </div>
                      <button
                        onClick={() => setShowReviewModal(true)}
                        className="flex items-center gap-1 text-[var(--primary-accent-text)] font-bold text-[10px] uppercase hover:opacity-80 transition-opacity"
                      >
                        <AddIcon /> Add Item
                      </button>
                    </div>
                    <div className="flex flex-col gap-3 max-h-[150px] overflow-y-auto pr-2 custom-scrollbar">
                      {reviewQueue.length > 0 ? (
                        reviewQueue.map((item) => (
                          <div
                            key={`${item.type}-${item.id}`}
                            className="flex items-center gap-3 pl-3 pr-2 py-2 rounded-2xl border-l-4 bg-[var(--bg-pill)] border border-[var(--border-subtle)] min-w-0"
                            style={{
                              borderLeftColor: item.urgent ? "#ba1a1a" : "rgb(var(--brand-570))",
                            }}
                          >
                            <div className="flex-1 min-w-0">
                              <p className="font-bold text-[var(--text-primary)] text-sm leading-tight truncate break-words max-w-full" title={item.title}>
                                {item.title}
                              </p>
                              {item.subtitle && (
                                <p className="text-[var(--text-secondary)] text-[10px] mt-0.5 truncate break-words max-w-full">
                                  {item.subtitle}
                                </p>
                              )}
                            </div>
                            <span className="flex-shrink-0 text-[9px] font-black uppercase tracking-wide px-2.5 py-1 rounded-full bg-[var(--primary-badge-bg)] text-[var(--primary-badge-text)]">
                              🔖 Review
                            </span>
                          </div>
                        ))
                      ) : (
                        <p className="text-gray-400 text-xs text-center py-4">
                          Nothing is due for review
                        </p>
                      )}
                    </div>
                    {reviewQueue.length > 0 && (
                      <button
                        onClick={() => navigate('/light-review')}
                        className="text-[var(--primary-accent-text)] font-bold text-[10px] uppercase tracking-wide hover:opacity-80 transition-opacity text-left"
                      >
                        Open Light Review →
                      </button>
                    )}
                  </div>

                  {/* Pre-Exam Checklist — local state with manual delete + confirmation */}
                  <div className="neu p-6 flex flex-col gap-4 flex-1 min-w-0">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <span className="text-[var(--text-muted)] text-xs tracking-[1.2px] uppercase font-bold leading-4">
                          Pre-Exam
                          <br />
                          Checklist
                        </span>
                        <span className="bg-emerald-500/10 text-emerald-500 font-bold text-[8px] px-2 py-0.5 rounded-full border border-emerald-500/20">
                          ACTIVE
                        </span>
                      </div>
                      <button
                        onClick={() => setShowChecklistModal(true)}
                        className="flex items-center gap-1 text-[var(--primary-accent-text)] font-bold text-[10px] uppercase hover:opacity-80 transition-opacity"
                      >
                        <AddIcon /> Add
                      </button>
                    </div>
                    <div className="flex flex-col gap-1 max-h-[180px] overflow-y-auto pr-2 pb-2 custom-scrollbar">
                      {checklist.length > 0 ? (
                        checklist.map((item) => (
                          <div
                            key={item.id}
                            className="flex items-center justify-between gap-3 p-3 rounded-2xl cursor-pointer hover:bg-[var(--bg-elevated)] transition-colors group min-w-0"
                            onClick={() => toggleCheck(item.id)}
                          >
                            <div className="flex items-center gap-3 flex-1 min-w-0">
                              <div
                                className={`w-5 h-5 rounded-md border-2 flex items-center justify-center flex-shrink-0 transition-all ${item.done ? "border-[var(--primary-accent)] bg-[var(--primary-accent-subtle)]" : "border-[var(--border-default)]"}`}
                              >
                                {item.done && <CheckIcon color="var(--primary-accent)" />}
                              </div>
                              <div className="flex-1 min-w-0">
                                <p
                                  className={`text-sm font-medium truncate break-words ${item.done ? "text-[var(--text-muted)] line-through" : "text-[var(--text-primary)]"}`}
                                  title={item.label}
                                >
                                  {item.label}
                                </p>
                                <div className="text-[10px] text-gray-400 flex items-center gap-2 mt-0.5">
                                  {item.category && (
                                    <span className={`px-1.5 py-0.5 rounded-md font-bold flex-shrink-0 ${item.category === "Exam Logistics" ? "bg-[#e6f0ff] text-[#0066cc]" : item.category === "Required Documents" ? "bg-[#fff0e6] text-[#ae4900]" : "bg-[#e6ffe6] text-[#008000]"}`}>
                                      {item.category}
                                    </span>
                                  )}
                                </div>
                              </div>
                            </div>
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                confirmDeleteChecklist(item.id);
                              }}
                              className="opacity-0 group-hover:opacity-100 transition-opacity p-1.5 rounded-lg hover:bg-red-50 text-gray-300 hover:text-red-500 flex-shrink-0"
                              title="Delete checklist item"
                            >
                              <Trash2 size={14} />
                            </button>
                          </div>
                        ))
                      ) : (
                        <p className="text-gray-400 text-xs text-center py-4">
                          Your pre-exam checklist is clear!
                        </p>
                      )}
                    </div>
                  </div>
                </div>

                {/* ── Today's Itinerary — from API todaySchedule ── */}
                <div className="neu p-8 flex flex-col gap-8">
                  <div className="flex items-center justify-between">
                    <div>
                      <span className="text-[var(--text-muted)] text-xs tracking-[1.2px] uppercase font-bold">
                        Upcoming Blocks
                      </span>
                      <h3 className="font-bold text-[var(--text-primary)] text-xl">
                        Today's Itinerary
                      </h3>
                    </div>
                    <button 
                      onClick={() => navigate('/schedule')}
                      className="flex items-center gap-1 text-[var(--primary-accent-text)] font-bold text-[var(--text-primary)] text-sm"
                    >
                      <RescheduleIcon /> Reschedule
                    </button>
                  </div>
                  <div className="flex flex-col gap-4 max-h-[280px] overflow-y-auto pr-2 custom-scrollbar">
                    {todaySchedule.length > 0 ? (
                      todaySchedule.map((item, i) => (
                        <div
                          key={i}
                          className="flex items-center gap-6 p-4 rounded-2xl hover:bg-[var(--bg-elevated)] transition-all"
                        >
                          <span className="text-[#484554] text-xs uppercase w-20 flex-shrink-0">
                            {item.time ?? "—"}
                          </span>
                          <div
                            className="rounded-full w-1 h-12"
                            style={{ background: themeColor(item.color) }}
                          />
                          <div className="flex-1">
                            <p className="font-bold text-[var(--text-primary)] text-base">
                              {item.subject}
                            </p>
                            <p className="text-[var(--text-secondary)] text-sm">
                              {item.topic}
                            </p>
                          </div>
                          {item.badge ? (
                            <span className="bg-[var(--bg-pill)] text-[var(--text-primary)] font-bold text-xs px-3 py-1 rounded-full border border-[var(--border-subtle)]">
                              {item.badge}
                            </span>
                          ) : (
                            <span className="text-gray-400 text-xs">
                              {item.duration}
                            </span>
                          )}
                        </div>
                      ))
                    ) : (
                      <p className="text-gray-400 text-sm text-center py-4">
                        No upcoming exams — add courses to see your itinerary
                      </p>
                    )}
                  </div>
                </div>
              </div>

              {/* ── Right Column ── */}
              <div className="lg:col-span-5 flex flex-col gap-6 min-w-0">
                {/* Distraction Log — wired */}
                <DistractionLog
                  summary={data?.distractionSummary}
                  onLog={handleLogDistraction}
                />

                {/* ── XP / Level / Leaderboard panel ── */}
                <div className="neu overflow-hidden flex flex-col h-[655px]">
                  <div className="p-6 flex flex-col gap-6 bg-gradient-to-br from-brand-570 to-brand-460 min-h-[190px]">
                    <div className="flex items-start justify-between text-white">
                      <div>
                        <p className="text-xs uppercase opacity-80 mb-1 font-bold">
                          Current Standing
                        </p>
                        <h3 className="font-bold text-2xl leading-8">
                          Level {level}
                          <br />
                          {levelTitle}
                        </h3>
                      </div>
                      <svg width="32" height="32" viewBox="0 0 24 24" fill="currentColor" className="text-white/20">
                        <path d="M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z" />
                      </svg>
                    </div>
                    <div className="flex flex-col gap-2">
                      <div className="flex justify-between text-white text-xs font-bold">
                        <span>{currentXp.toLocaleString()} XP</span>
                        <span>{nextLevelXp.toLocaleString()} XP</span>
                      </div>
                      <div className="h-2 rounded-full bg-white/20 overflow-hidden">
                        <div
                          className="h-full bg-[#6bfe9c] transition-all duration-700"
                          style={{ width: `${xpProgressPct}%` }}
                        />
                      </div>
                    </div>
                  </div>

                  <div className="p-6 flex flex-col gap-6">
                    {/* Recent Achievements */}
                    <div className="flex flex-col gap-4">
                      <span className="text-[#484554] text-[10px] font-bold uppercase tracking-widest">
                        Recent Achievements
                      </span>
                      <div className="flex gap-4">
                        {badgeDisplay.map((badge, i) => (
                          <div
                            key={i}
                            className={`w-12 h-12 rounded-full ${badge.fallback?.bg || badge.bg || "bg-gray-100"} flex items-center justify-center shadow-sm overflow-hidden border-2 border-white`}
                          >
                            {!badge.isPlaceholder ? (
                              <img 
                                src={badge.imageUrl} 
                                alt={badge.key} 
                                className="w-full h-full object-cover"
                                onError={(e) => {
                                  e.target.style.display = 'none';
                                  if (e.target.nextSibling) e.target.nextSibling.style.display = 'flex';
                                }}
                              />
                            ) : null}
                            <div 
                              className="items-center justify-center w-full h-full" 
                              style={{ display: badge.isPlaceholder ? 'flex' : 'none' }}
                            >
                              {badge.fallback?.icon || badge.icon}
                            </div>
                          </div>
                        ))}
                      </div>
                    </div>

                    {/* Leaderboard */}
                    <div className="flex flex-col gap-4">
                      <span className="text-[#484554] text-xs font-bold uppercase">
                        Cohort Leaderboard
                      </span>
                      {leaderboard.slice(0, 4).map((entry) =>
                        entry.currentUser ? (
                          // Highlighted current user row
                          <div
                            key={entry.userId}
                            className="flex items-center gap-4 p-2 rounded-2xl bg-[var(--bg-pill-active)] ring-1 ring-[var(--primary-accent-glow)]"
                          >
                            <span className="font-bold text-[var(--primary-accent-text)] w-4">
                              {entry.rank}
                            </span>
                            <Avatar src={entry.avatarUrl} name={entry.username} />
                            <div className="flex-1 min-w-0">
                              <p title={entry.username} className="font-bold text-[var(--primary-accent-text)] text-sm truncate">
                                {entry.username} (You)
                              </p>
                              <p className="text-[10px] text-[var(--primary-accent-text)]">
                                {entry.focusHours} hrs focused
                              </p>
                            </div>
                          </div>
                        ) : (
                          // Other users row
                          <div
                            key={entry.userId}
                            className="flex items-center gap-4"
                          >
                            <span className="font-bold text-[var(--primary-accent-text)] w-4">
                              {entry.rank}
                            </span>
                            <Avatar src={entry.avatarUrl} name={entry.username} />
                            <div className="flex-1 min-w-0">
                              <p title={entry.username} className="font-bold text-[var(--text-primary)] text-sm truncate">
                                {entry.username}
                              </p>
                              <p className="text-[10px] text-[var(--text-secondary)]">
                                {entry.focusHours} hrs focused
                              </p>
                            </div>
                          </div>
                        ),
                      )}
                      <button 
                        onClick={() => navigate('/leaderboard')}
                        className="w-full bg-[var(--primary-badge-bg)] text-[var(--primary-accent-text)] font-bold text-sm py-3 rounded-3xl hover:opacity-90 transition-all border border-[var(--border-subtle)]"
                      >
                        View Full Standings
                      </button>
                    </div>
                  </div>
                </div>

                {/* Weekly Insight card — Image background */}
                <div className="rounded-3xl overflow-hidden relative h-[192px] shadow-lg flex items-center justify-center text-center p-8">
                  <img src={weeklyInsightBg} alt="Abstract Background" className="absolute inset-0 w-full h-full object-cover" />
                  <div className="absolute inset-0 bg-black/45" />
                  
                  {/* Top Left Label */}
                  <span className="absolute top-6 left-6 text-[#ffdfa0] text-[10px] font-black uppercase tracking-widest z-10">
                    Weekly Insight
                  </span>
                  
                  {/* Centered Quote */}
                  <p className="relative z-10 font-extrabold text-white text-lg leading-relaxed max-w-[400px] drop-shadow-lg">
                    "{weeklyQuote}"
                  </p>
                </div>
              </div>
            </div>
          </div>

          {/* ── Add Review Item Modal ── */}
          {showReviewModal && (
            <div className="fixed inset-0 bg-black/40 backdrop-blur-sm flex items-center justify-center z-50">
              <div className="bg-[var(--bg-surface)] text-[var(--text-primary)] border border-[var(--border-subtle)] rounded-3xl p-8 w-full max-w-md shadow-2xl">
                <div className="flex justify-between items-center mb-2">
                  <h3 className="font-bold text-xl text-[var(--text-primary)]">Flag Item for Review</h3>
                  <button onClick={() => { setShowReviewModal(false); setNewReviewTitle(""); setNewReviewNotes(""); }}>
                    <CloseIcon />
                  </button>
                </div>
                <p className="text-[var(--text-secondary)] text-xs mb-6 leading-relaxed">
                  Add a topic or concept you want to revisit. It will appear in your Light Review flashcard queue.
                </p>
                <div className="flex flex-col gap-4">
                  <div className="flex flex-col gap-1">
                    <label className="text-[var(--text-muted)] text-xs font-bold uppercase tracking-wider">Topic / Title *</label>
                    <input
                      type="text"
                      maxLength={80}
                      placeholder="e.g. Laplace Transforms, Chapter 5 Summary..."
                      value={newReviewTitle}
                      onChange={(e) => setNewReviewTitle(e.target.value)}
                      className="border border-[var(--border-default)] bg-[var(--bg-input)] text-[var(--text-primary)] rounded-xl p-3 text-sm outline-none focus:border-[var(--primary-accent)] focus:ring-2 focus:ring-[var(--primary-accent-glow)] transition-all"
                    />
                  </div>
                  <div className="flex flex-col gap-1">
                    <label className="text-[var(--text-muted)] text-xs font-bold uppercase tracking-wider">Key Notes / Summary</label>
                    <textarea
                      rows={4}
                      placeholder="Write the key points, formulas, or concepts you want to remember when this card flips..."
                      value={newReviewNotes}
                      onChange={(e) => setNewReviewNotes(e.target.value)}
                      className="border border-[var(--border-default)] bg-[var(--bg-input)] text-[var(--text-primary)] rounded-xl p-3 text-sm outline-none focus:border-[var(--primary-accent)] focus:ring-2 focus:ring-[var(--primary-accent-glow)] transition-all resize-none"
                    />
                  </div>
                  <button
                    onClick={handleAddReviewItem}
                    disabled={submittingReview || !newReviewTitle.trim()}
                    className="bg-[var(--primary-accent)] text-white font-bold py-3 rounded-xl hover:opacity-90 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                  >
                    {submittingReview ? "Adding..." : "Add to Review Queue"}
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* ── Add Checklist Item Modal (Exam) ── */}
          {showChecklistModal && (
            <div className="fixed inset-0 bg-black/40 backdrop-blur-sm flex items-center justify-center z-50">
              <div className="bg-[var(--bg-surface)] text-[var(--text-primary)] border border-[var(--border-subtle)] rounded-3xl p-8 w-full max-w-md shadow-2xl">
                <div className="flex justify-between items-center mb-6">
                  <h3 className="font-bold text-xl">
                    Add Item to Pre‑Exam Checklist
                  </h3>
                  <button onClick={() => setShowChecklistModal(false)}>
                    <CloseIcon />
                  </button>
                </div>
                <div className="flex flex-col gap-4">
                  <div className="flex flex-col gap-1">
                    <label className="text-[var(--text-muted)] text-xs font-bold uppercase tracking-wider">Category</label>
                    <select
                      value={newChecklistCategory}
                      onChange={(e) => setNewChecklistCategory(e.target.value)}
                      className="border border-[var(--border-default)] rounded-xl p-3 text-sm outline-none focus:border-[var(--primary-accent)] bg-[var(--bg-input)] text-[var(--text-primary)]"
                    >
                      <option value="Exam Logistics">Exam Logistics</option>
                      <option value="Required Documents">Required Documents</option>
                      <option value="Personal & Health">Personal & Health</option>
                    </select>
                  </div>
                  <div className="flex flex-col gap-1">
                    <label className="text-[var(--text-muted)] text-xs font-bold uppercase tracking-wider">Task Label</label>
                    <input
                      type="text"
                      maxLength={100}
                      placeholder="e.g. Know exam room/location"
                      value={newChecklistLabel}
                      onChange={(e) => setNewChecklistLabel(e.target.value)}
                      className="border border-[var(--border-default)] rounded-xl p-3 text-sm outline-none focus:border-[var(--primary-accent)] bg-[var(--bg-input)] text-[var(--text-primary)]"
                    />
                  </div>
                  <button
                    onClick={handleAddChecklistItem}
                    disabled={!newChecklistLabel.trim()}
                    className="mt-2 bg-[var(--primary-accent)] text-white font-bold py-3 rounded-xl hover:opacity-90 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                  >
                    Add Item
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* ── Daily Goal Update Modal ── */}
          {showGoalModal && (
            <div className="fixed inset-0 bg-black/40 backdrop-blur-sm flex items-center justify-center z-50">
              <div className="bg-[var(--bg-surface)] text-[var(--text-primary)] border border-[var(--border-subtle)] rounded-3xl p-8 w-full max-w-md shadow-2xl">
                <div className="flex justify-between items-center mb-6">
                  <h3 className="font-bold text-xl">Update Daily Study Goal</h3>
                  <button onClick={() => setShowGoalModal(false)}>
                    <CloseIcon />
                  </button>
                </div>
                <div className="flex flex-col gap-6">
                  <div className="text-center space-y-2">
                    <p className="text-4xl font-black text-[var(--primary-accent-text)]">
                      {newDailyGoal} <span className="text-lg text-gray-400">hrs</span>
                    </p>
                    <p className="text-xs text-gray-500 font-medium uppercase tracking-widest">
                      Your Daily Target
                    </p>
                  </div>
                  
                  <div className="flex items-center gap-4 bg-[var(--bg-pill)] p-4 rounded-2xl">
                    <button
                      onClick={() => setNewDailyGoal(prev => Math.max(0.5, parseFloat((prev - 0.5).toFixed(1))))}
                      className="w-12 h-12 rounded-full bg-[var(--bg-surface)] text-[var(--primary-accent-text)] border border-[var(--border-subtle)] font-bold text-2xl flex items-center justify-center shadow-sm hover:scale-110 transition-all"
                    >
                      −
                    </button>
                    <input
                      type="range"
                      min="0.5"
                      max="12"
                      step="0.5"
                      value={newDailyGoal}
                      onChange={(e) => setNewDailyGoal(parseFloat(e.target.value))}
                      className="flex-1 h-2 bg-[#d8dfff] rounded-lg appearance-none cursor-pointer accent-brand-570"
                    />
                    <button
                      onClick={() => setNewDailyGoal(prev => Math.min(12, parseFloat((prev + 0.5).toFixed(1))))}
                      className="w-12 h-12 rounded-full bg-[var(--bg-surface)] text-[var(--primary-accent-text)] border border-[var(--border-subtle)] font-bold text-2xl flex items-center justify-center shadow-sm hover:scale-110 transition-all"
                    >
                      +
                    </button>
                  </div>

                  <p className="text-[10px] text-gray-400 text-center leading-relaxed">
                    Setting a realistic goal helps maintain consistency. 
                    You can change this anytime.
                  </p>

                  <button
                    onClick={handleUpdateDailyGoal}
                    disabled={submittingGoal}
                    className="w-full bg-[var(--primary-accent)] text-white font-bold py-4 rounded-2xl hover:opacity-90 shadow-lg shadow-[var(--primary-accent-glow)] transition-all active:scale-[0.98] disabled:opacity-50"
                  >
                    {submittingGoal ? "Saving..." : "Set as Daily Goal"}
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* ── Confirmation Modal for Checklist Item Delete ── */}
          <ConfirmDialog
            isOpen={!!checklistToDelete}
            onClose={() => setChecklistToDelete(null)}
            onConfirm={handleDeleteChecklistConfirmed}
            title="Delete Checklist Item?"
            message="Are you sure you want to delete this item from your pre-exam checklist?"
          />
        </main>
      </div>
    </div>
  );
}
