import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { Compass, Loader2 } from "lucide-react";
import api from "../../services/api";

export default function StudySuggestion() {
  const navigate = useNavigate();
  const [suggestion, setSuggestion] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const topic = suggestion?.topic;

  const handleAsk = async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await api.get("/study-suggestion");
      setSuggestion(res.data);
    } catch (err) {
      console.error("Failed to get a study suggestion:", err);
      setSuggestion(null);
      setError("Could not get a suggestion. Please try again.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <section className="neu p-5 sm:p-8 flex flex-col gap-5">
      <button
        type="button"
        onClick={handleAsk}
        disabled={loading}
        className="btn-primary self-start flex items-center gap-2 px-6 py-3 font-bold disabled:opacity-60"
      >
        {loading ? <Loader2 size={18} className="animate-spin" /> : <Compass size={18} />}
        What should I study now?
      </button>

      <div aria-live="polite" className="empty:hidden">
        {error && <p className="text-sm font-semibold text-red-500">{error}</p>}
        {suggestion && !topic && (
          <p className="text-sm font-medium text-[var(--text-secondary)]">{suggestion.message}</p>
        )}
        {topic && (
          <div className="flex flex-col gap-3">
            <div>
              <p className="text-xs font-bold uppercase tracking-widest text-[var(--text-muted)]">{topic.subjectName}</p>
              <h3 className="text-xl font-extrabold text-[var(--text-primary)] break-words">{topic.title}</h3>
            </div>
            <ul className="list-disc pl-5 text-sm font-medium text-[var(--text-secondary)]">
              {topic.reasons.map((reason) => (
                <li key={reason}>{reason}</li>
              ))}
            </ul>
            <button
              type="button"
              onClick={() => navigate(topic.review ? "/light-review" : "/focus")}
              className="neu-btn self-start px-5 py-2.5 text-sm font-bold text-[var(--primary-accent-text)]"
            >
              {topic.review ? "Review it now" : "Start a focus session"}
            </button>
          </div>
        )}
      </div>
    </section>
  );
}
