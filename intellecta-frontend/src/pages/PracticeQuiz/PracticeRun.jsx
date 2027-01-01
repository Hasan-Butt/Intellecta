import { useState } from "react";

/** Practice only: answers are checked in the browser and are not recorded. */
export default function PracticeRun({ quiz, onClose }) {
  const [answers, setAnswers] = useState({});
  const [checked, setChecked] = useState(false);
  const total = quiz.questions.length;
  const score = quiz.questions.filter((question, i) => answers[i] === question.correctOptionIndex).length;

  const optionStyle = (question, i, position) => {
    if (!checked) return "";
    if (position === question.correctOptionIndex) return "text-emerald-600 font-bold";
    return answers[i] === position ? "text-red-500 line-through" : "";
  };

  const handleRetry = () => {
    setAnswers({});
    setChecked(false);
  };

  return (
    <section className="neu p-5 sm:p-8 flex flex-col gap-6">
      <h2 className="text-xl font-extrabold text-[var(--text-primary)] break-words">{quiz.title}</h2>
      {quiz.questions.map((question, i) => (
        <fieldset key={i} disabled={checked} className="flex flex-col gap-2 text-[var(--text-primary)]">
          <legend className="font-semibold mb-2 break-words">{i + 1}. {question.text}</legend>
          {question.options.map((option, position) => (
            <label key={position} className={`flex items-center gap-3 text-sm break-words ${optionStyle(question, i, position)}`}>
              <input
                type="radio"
                name={`question-${i}`}
                checked={answers[i] === position}
                onChange={() => setAnswers((all) => ({ ...all, [i]: position }))}
              />
              {option}
            </label>
          ))}
          {checked && (
            <p className="text-sm font-medium text-[var(--text-secondary)] break-words">
              {answers[i] === question.correctOptionIndex
                ? "Right."
                : `The right answer is "${question.options[question.correctOptionIndex]}".`}{" "}
              {question.explanation}
            </p>
          )}
        </fieldset>
      ))}
      <p role="status" className="text-lg font-extrabold text-[var(--text-primary)] empty:hidden">
        {checked && `You got ${score} of ${total} right.`}
      </p>
      <div className="flex flex-wrap gap-3">
        {checked ? (
          <button type="button" onClick={handleRetry} className="btn-primary px-6 py-3 font-bold">Try again</button>
        ) : (
          <button
            type="button"
            disabled={Object.keys(answers).length < total}
            onClick={() => setChecked(true)}
            className="btn-primary px-6 py-3 font-bold disabled:opacity-60"
          >
            Check answers
          </button>
        )}
        <button type="button" onClick={onClose} className="neu-btn px-6 py-3 font-bold text-[var(--text-secondary)]">Back</button>
      </div>
    </section>
  );
}
