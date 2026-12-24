import { useEffect, useState } from "react";
import { Loader2, Trash2 } from "lucide-react";
import { getAiStatus } from "../../services/aiService";
import { createTopics, suggestTopicsFromSyllabus } from "../../services/coverageService";

const MAX_PDF_BYTES = 10 * 1024 * 1024;

const fieldClass = "w-full px-4 py-2.5 neu-inset bg-transparent border-none text-sm text-gray-800 font-medium outline-none";

/** Turns a course outline into topics. Nothing is saved until the student presses Add. */
export default function SyllabusImport({ subject, exams, onAdded }) {
  const [ai, setAi] = useState(null);
  const [file, setFile] = useState(null);
  const [topics, setTopics] = useState(null);
  const [alreadyTracked, setAlreadyTracked] = useState(0);
  const [examId, setExamId] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    getAiStatus()
      .then((res) => setAi(res.data))
      .catch(() => setError("Could not check whether AI features are available. Please close this and try again."));
  }, []);

  const run = async (action, errorText) => {
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (err) {
      console.error(errorText, err);
      setError(err.response?.data?.message || errorText);
    } finally {
      setBusy(false);
    }
  };

  const handleFile = (e) => {
    const chosen = e.target.files[0] || null;
    const tooLarge = chosen !== null && chosen.size > MAX_PDF_BYTES;
    setError(tooLarge ? "This PDF is too large. The limit is 10 MB." : null);
    setFile(tooLarge ? null : chosen);
  };

  const handleSuggest = () =>
    run(async () => {
      const res = await suggestTopicsFromSyllabus(subject.id, file);
      // The id only keeps React's inputs apart when a topic is removed.
      setTopics(res.data.topics.map((topic, id) => ({ ...topic, id })));
      setAlreadyTracked(res.data.alreadyTracked);
    }, "Could not read the course outline. Please try again.");

  const handleAdd = () =>
    run(async () => {
      await createTopics(
        subject.id,
        examId ? Number(examId) : null,
        topics.map(({ title, description }) => ({ title: title.trim(), description: description?.trim() || null }))
      );
      onAdded();
    }, "Could not add the topics. Please try again.");

  const change = (id, changes) =>
    setTopics((all) => all.map((topic) => (topic.id === id ? { ...topic, ...changes } : topic)));

  const errorMessage = error && <p role="alert" className="text-sm font-semibold text-red-500">{error}</p>;

  if (!ai) return errorMessage || <p className="text-sm text-gray-500">Loading...</p>;
  if (!ai.available) return <p className="text-sm text-gray-500">AI features are not set up on this server yet.</p>;

  if (!topics) {
    return (
      <>
        <p className="text-sm text-gray-500">
          Upload the course outline for {subject.name} and AI will suggest its topics. You can change them before
          anything is saved.
        </p>
        <label className="flex flex-col gap-2 text-xs font-bold text-gray-600">
          Course outline (PDF, up to 10 MB)
          <input type="file" accept="application/pdf" onChange={handleFile} className="text-sm font-medium" />
        </label>
        {errorMessage}
        <button
          type="button"
          onClick={handleSuggest}
          disabled={!file || busy || ai.remainingToday === 0}
          className="btn-primary flex items-center justify-center gap-2 px-6 py-3 text-sm font-bold disabled:opacity-50"
        >
          {busy && <Loader2 size={14} className="animate-spin" />}
          {busy ? "Reading the outline..." : "Suggest topics"}
        </button>
        <p className="text-xs text-gray-400">
          The PDF is sent to an AI service and is not stored in Intellecta. AI requests left today: {ai.remainingToday}.
        </p>
      </>
    );
  }

  const incomplete = topics.some((topic) => !topic.title.trim());
  return (
    <>
      <p className="text-sm text-gray-500">
        {topics.length > 0
          ? "AI can miss or misread topics. Correct the list, then add it to the tracker."
          : "There is nothing left to add."}
        {alreadyTracked > 0 && ` Left out because you already track them: ${alreadyTracked}.`}
      </p>
      <ul className="flex flex-col gap-4">
        {topics.map((topic, index) => (
          <li key={topic.id} className="flex items-start gap-2">
            <div className="flex-1 min-w-0 flex flex-col gap-2">
              <input
                aria-label={`Topic ${index + 1}`}
                className={`${fieldClass} font-bold`}
                maxLength={200}
                value={topic.title}
                onChange={(e) => change(topic.id, { title: e.target.value })}
              />
              <input
                aria-label={`Description of topic ${index + 1}`}
                placeholder="Description (optional)"
                className={fieldClass}
                maxLength={255}
                value={topic.description || ""}
                onChange={(e) => change(topic.id, { description: e.target.value })}
              />
            </div>
            <button
              type="button"
              aria-label={`Remove topic ${index + 1}`}
              onClick={() => setTopics((all) => all.filter((t) => t.id !== topic.id))}
              className="p-2 text-gray-400 hover:text-red-500"
            >
              <Trash2 size={16} />
            </button>
          </li>
        ))}
      </ul>
      {exams.length > 0 && topics.length > 0 && (
        <label className="flex flex-col gap-2 text-xs font-bold text-gray-600">
          Exam for these topics (optional)
          <select className={fieldClass} value={examId} onChange={(e) => setExamId(e.target.value)}>
            <option value="">No exam</option>
            {exams.map((exam) => (
              <option key={exam.id} value={exam.id}>{exam.name}</option>
            ))}
          </select>
        </label>
      )}
      {incomplete && <p className="text-sm font-semibold text-red-500">Give every topic a name, or remove it.</p>}
      {errorMessage}
      <button
        type="button"
        onClick={handleAdd}
        disabled={topics.length === 0 || incomplete || busy}
        className="btn-primary flex items-center justify-center gap-2 px-6 py-3 text-sm font-bold disabled:opacity-50"
      >
        {busy && <Loader2 size={14} className="animate-spin" />}
        {topics.length === 1 ? "Add 1 topic" : `Add ${topics.length} topics`}
      </button>
    </>
  );
}
