import { useCallback, useEffect, useState } from "react";
import Swal from "sweetalert2";
import { Loader2, Sparkles, Trash2 } from "lucide-react";
import Navbar from "../../components/dashboard/Navbar";
import Sidebar from "../../components/dashboard/StudentSidebar";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import { getAiStatus } from "../../services/aiService";
import { getAllNotes } from "../../services/notesService";
import {
  deletePracticeQuiz, draftPracticeQuiz, getPracticeQuiz, getPracticeQuizzes, savePracticeQuiz,
} from "../../services/practiceQuizService";
import DraftReview from "./DraftReview";
import PracticeRun from "./PracticeRun";

const QUESTION_COUNTS = [3, 5, 10];

const showError = (err, fallback) =>
  Swal.fire({ icon: "error", title: "Error", text: err.response?.data?.message || fallback });

export default function PracticeQuizzesPage() {
  const [ai, setAi] = useState(null);
  const [notes, setNotes] = useState([]);
  const [quizzes, setQuizzes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [noteId, setNoteId] = useState("");
  const [questionCount, setQuestionCount] = useState(5);
  const [draft, setDraft] = useState(null);
  const [running, setRunning] = useState(null);
  const [deleting, setDeleting] = useState(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setLoadFailed(false);
    try {
      const [status, allNotes, saved] = await Promise.all([getAiStatus(), getAllNotes(), getPracticeQuizzes()]);
      setAi(status.data);
      setNotes(allNotes.data);
      setQuizzes(saved.data);
    } catch (err) {
      console.error("Failed to load practice quizzes:", err);
      setLoadFailed(true);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const run = async (action, errorText) => {
    setBusy(true);
    try {
      await action();
    } catch (err) {
      showError(err, errorText);
    } finally {
      setBusy(false);
    }
  };

  const handleDraft = () =>
    run(async () => {
      try {
        const res = await draftPracticeQuiz(Number(noteId), questionCount);
        setDraft(res.data);
      } finally {
        getAiStatus().then((res) => setAi(res.data)).catch(() => {});
      }
    }, "Could not create the draft. Please try again.");

  const handleSave = (quiz) =>
    run(async () => {
      await savePracticeQuiz(quiz);
      setDraft(null);
      await load();
    }, "Could not save the quiz. Your draft is still here, so please try again.");

  const handleOpen = (id) =>
    run(async () => setRunning((await getPracticeQuiz(id)).data), "Could not open the quiz. Please try again.");

  const handleDelete = (id) =>
    run(async () => {
      await deletePracticeQuiz(id);
      setQuizzes((all) => all.filter((quiz) => quiz.id !== id));
    }, "Could not delete the quiz. Please try again.");

  const generator = (
    <section className="neu p-5 sm:p-8 flex flex-col gap-4">
      <h2 className="text-xl font-extrabold text-[var(--text-primary)]">Make a quiz from a note</h2>
      {!ai?.available ? (
        <p className="text-sm font-medium text-[var(--text-secondary)]">AI features are not set up on this server yet.</p>
      ) : notes.length === 0 ? (
        <p className="text-sm font-medium text-[var(--text-secondary)]">Write a note first, then come back to turn it into a quiz.</p>
      ) : (
        <>
          <div className="flex flex-col sm:flex-row gap-4">
            <label className="flex flex-col gap-2 flex-1 min-w-0 text-sm font-bold text-[var(--text-primary)]">
              Note
              <select className="neu-inset px-4 py-3 font-medium" value={noteId} onChange={(e) => setNoteId(e.target.value)}>
                <option value="">Choose a note</option>
                {notes.map((note) => (
                  <option key={note.id} value={note.id}>{note.title}</option>
                ))}
              </select>
            </label>
            <label className="flex flex-col gap-2 text-sm font-bold text-[var(--text-primary)]">
              Questions
              <select className="neu-inset px-4 py-3 font-medium" value={questionCount} onChange={(e) => setQuestionCount(Number(e.target.value))}>
                {QUESTION_COUNTS.map((count) => (
                  <option key={count} value={count}>{count}</option>
                ))}
              </select>
            </label>
          </div>
          <button
            type="button"
            onClick={handleDraft}
            disabled={!noteId || busy || ai.remainingToday === 0}
            className="btn-primary self-start flex items-center gap-2 px-6 py-3 font-bold disabled:opacity-60"
          >
            {busy ? <Loader2 size={18} className="animate-spin" /> : <Sparkles size={18} />}
            Create draft
          </button>
          <p className="text-xs font-medium text-[var(--text-muted)]">
            The text of the note is sent to an AI service. AI requests left today: {ai.remainingToday}.
          </p>
        </>
      )}
    </section>
  );

  const savedQuizzes = (
    <section className="neu p-5 sm:p-8 flex flex-col gap-4">
      <h2 className="text-xl font-extrabold text-[var(--text-primary)]">Saved quizzes</h2>
      {quizzes.length === 0 && (
        <p className="text-sm font-medium text-[var(--text-secondary)]">You have no practice quizzes yet.</p>
      )}
      <ul className="flex flex-col gap-3">
        {quizzes.map((quiz) => (
          <li key={quiz.id} className="flex items-center gap-3">
            <div className="flex-1 min-w-0">
              <p className="font-bold text-[var(--text-primary)] break-words">{quiz.title}</p>
              <p className="text-xs font-medium text-[var(--text-muted)]">
                {quiz.questionCount} {quiz.questionCount === 1 ? "question" : "questions"}
              </p>
            </div>
            <button
              type="button"
              aria-label={`Practise ${quiz.title}`}
              disabled={busy}
              onClick={() => handleOpen(quiz.id)}
              className="neu-btn px-5 py-2 text-sm font-bold text-[var(--primary-accent-text)]"
            >
              Practise
            </button>
            <button
              type="button"
              aria-label={`Delete ${quiz.title}`}
              disabled={busy}
              onClick={() => setDeleting(quiz)}
              className="p-2 text-[var(--text-muted)] hover:text-red-500"
            >
              <Trash2 size={18} />
            </button>
          </li>
        ))}
      </ul>
    </section>
  );

  return (
    <div className="flex-1 flex flex-col min-w-0">
      <Navbar />
      <div className="min-h-screen flex w-full bg-[var(--bg-page)]">
        <Sidebar />
        <main className="flex-1 min-w-0 p-4 md:p-10">
          <div className="max-w-3xl mx-auto flex flex-col gap-6">
            <h1 className="text-3xl font-extrabold text-[var(--text-primary)]">Practice quizzes</h1>
            {loading && <p className="text-[var(--text-secondary)]">Loading...</p>}
            {loadFailed && (
              <div className="flex flex-wrap items-center gap-3">
                <p className="text-sm font-semibold text-red-500">Could not load your practice quizzes.</p>
                <button type="button" onClick={load} className="neu-btn px-5 py-2 text-sm font-bold">Try again</button>
              </div>
            )}
            {!loading && !loadFailed && (
              draft ? <DraftReview draft={draft} saving={busy} onSave={handleSave} onDiscard={() => setDraft(null)} />
                : running ? <PracticeRun quiz={running} onClose={() => setRunning(null)} />
                  : <>{generator}{savedQuizzes}</>
            )}
          </div>
        </main>
      </div>
      <ConfirmDialog
        isOpen={deleting !== null}
        onClose={() => setDeleting(null)}
        onConfirm={() => handleDelete(deleting.id)}
        title={`Delete "${deleting?.title}"?`}
        message="This practice quiz will be permanently deleted."
      />
    </div>
  );
}
