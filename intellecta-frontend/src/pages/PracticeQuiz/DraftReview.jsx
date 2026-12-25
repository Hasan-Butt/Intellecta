import { useState } from "react";
import { Trash2 } from "lucide-react";

const isBlank = (text) => !text.trim();

/** Lets the student correct AI questions. Nothing is saved until they press Save. */
export default function DraftReview({ draft, saving, onSave, onDiscard }) {
  const [title, setTitle] = useState(draft.title);
  // The id only keeps React's inputs apart when a question is removed.
  const [questions, setQuestions] = useState(() => draft.questions.map((question, id) => ({ ...question, id })));

  const change = (id, changes) =>
    setQuestions((all) => all.map((question) => (question.id === id ? { ...question, ...changes } : question)));

  const changeOption = (question, position, text) =>
    change(question.id, { options: question.options.map((option, i) => (i === position ? text : option)) });

  const incomplete =
    isBlank(title) || questions.length === 0 || questions.some((q) => isBlank(q.text) || q.options.some(isBlank));

  const handleSave = () => onSave({ title, questions: questions.map(({ id, ...question }) => question) });

  return (
    <section className="neu p-5 sm:p-8 flex flex-col gap-6">
      <div>
        <h2 className="text-xl font-extrabold text-[var(--text-primary)]">Review your draft</h2>
        <p className="text-sm font-medium text-[var(--text-secondary)]">
          AI can be wrong. Check each question and its right answer. Nothing is saved until you press Save quiz.
        </p>
      </div>

      <label className="flex flex-col gap-2 text-sm font-bold text-[var(--text-primary)]">
        Quiz title
        <input className="neu-inset px-4 py-3 font-medium" value={title} maxLength={200} onChange={(e) => setTitle(e.target.value)} />
      </label>

      {questions.map((question, index) => (
        <fieldset key={question.id} className="flex flex-col gap-3 border-t border-[var(--border-default)] pt-5">
          <legend className="sr-only">Question {index + 1}</legend>
          <div className="flex items-start gap-3">
            <textarea
              aria-label={`Question ${index + 1}`}
              className="neu-inset flex-1 min-w-0 px-4 py-3 font-semibold"
              rows={2}
              maxLength={1000}
              value={question.text}
              onChange={(e) => change(question.id, { text: e.target.value })}
            />
            <button
              type="button"
              aria-label={`Remove question ${index + 1}`}
              onClick={() => setQuestions((all) => all.filter((q) => q.id !== question.id))}
              className="p-2 text-[var(--text-muted)] hover:text-red-500"
            >
              <Trash2 size={18} />
            </button>
          </div>
          {question.options.map((option, position) => (
            <div key={position} className="flex items-center gap-3">
              <input
                type="radio"
                name={`correct-${question.id}`}
                aria-label={`Answer ${position + 1} of question ${index + 1} is right`}
                checked={question.correctOptionIndex === position}
                onChange={() => change(question.id, { correctOptionIndex: position })}
              />
              <input
                aria-label={`Answer ${position + 1} of question ${index + 1}`}
                className="neu-inset flex-1 min-w-0 px-4 py-2 text-sm font-medium"
                maxLength={500}
                value={option}
                onChange={(e) => changeOption(question, position, e.target.value)}
              />
            </div>
          ))}
          <label className="flex flex-col gap-1 text-xs font-bold text-[var(--text-muted)]">
            Explanation (optional)
            <textarea
              className="neu-inset px-4 py-2 text-sm font-medium"
              rows={2}
              maxLength={2000}
              value={question.explanation || ""}
              onChange={(e) => change(question.id, { explanation: e.target.value })}
            />
          </label>
        </fieldset>
      ))}

      {incomplete && (
        <p className="text-sm font-semibold text-red-500">
          {questions.length === 0
            ? "Every question was removed. Discard this draft and create a new one."
            : "Fill in the title and every question and answer before saving."}
        </p>
      )}
      <div className="flex flex-wrap gap-3">
        <button type="button" disabled={incomplete || saving} onClick={handleSave} className="btn-primary px-6 py-3 font-bold disabled:opacity-60">
          {saving ? "Saving..." : "Save quiz"}
        </button>
        <button type="button" disabled={saving} onClick={onDiscard} className="neu-btn px-6 py-3 font-bold text-[var(--text-secondary)]">
          Discard
        </button>
      </div>
    </section>
  );
}
