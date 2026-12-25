import { useState } from "react";
import { CalendarPlus } from "lucide-react";
import { getExamsBySubject } from "../../services/coverageService";
import { buildCalendar, downloadCalendar, localToday } from "../../utils/calendar";

export default function CalendarExport({ userId, courses, schedule }) {
  const [startTime, setStartTime] = useState("17:00");
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState(null);
  // A saved plan can have started before today.
  const blocks = (schedule?.blocks || []).filter((block) => block.date >= localToday());

  const handleExport = async () => {
    setLoading(true);
    setMessage(null);
    try {
      const subjectIds = [...new Set(courses.map((c) => c.subjectId).filter(Boolean))];
      const responses = await Promise.all(subjectIds.map((id) => getExamsBySubject(id)));
      const exams = responses.flatMap((res) => res.data || []);
      const calendar = buildCalendar({ userId, courses, exams, blocks, startTime: startTime || "17:00" });
      if (calendar) downloadCalendar(calendar);
      else setMessage("There are no upcoming exams or study blocks to export yet.");
    } catch (e) {
      console.error(e);
      setMessage("Could not load your exams, so nothing was exported. Please try again.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <section
      className="rounded-3xl p-5 sm:p-8 mb-8 flex flex-col sm:flex-row sm:items-center justify-between gap-5"
      style={{ backgroundColor: "var(--bg-surface)", boxShadow: "var(--panel-shadow)" }}
    >
      <div>
        <h2 className="font-extrabold text-lg" style={{ color: "var(--text-primary)" }}>
          Add to your calendar
        </h2>
        <p className="text-[13px] font-medium mt-1 max-w-md" style={{ color: "var(--text-secondary)" }}>
          {blocks.length > 0
            ? "Download your upcoming exams and this week's study blocks as an .ics file."
            : "Download your upcoming exams as an .ics file. Generate a schedule to include study blocks."}
        </p>
        {message && (
          <p role="alert" className="text-[13px] font-semibold mt-2" style={{ color: "var(--text-primary)" }}>
            {message}
          </p>
        )}
      </div>
      <div className="flex flex-wrap items-center gap-4">
        {blocks.length > 0 && (
          <label className="flex items-center gap-2 text-[13px] font-semibold" style={{ color: "var(--text-secondary)" }}>
            Start studying at
            <input
              type="time"
              value={startTime}
              onChange={(e) => setStartTime(e.target.value)}
              className="rounded-xl px-3 py-2 border bg-transparent"
              style={{ borderColor: "var(--border-default)", color: "var(--text-primary)" }}
            />
          </label>
        )}
        <button
          type="button"
          onClick={handleExport}
          disabled={loading}
          className="btn-primary px-6 py-3 font-bold flex items-center gap-2 disabled:opacity-60"
        >
          <CalendarPlus size={16} /> {loading ? "Preparing…" : "Export calendar"}
        </button>
      </div>
    </section>
  );
}
