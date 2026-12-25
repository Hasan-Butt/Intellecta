import { useState } from "react";
import { History } from "lucide-react";

const hoursText = (hours) => `${hours} ${hours === 1 ? "hour" : "hours"}`;

/** Offers to plan missed study time again. onReschedule gets the hours per day and rejects when it fails. */
export default function BehindBanner({ schedule, onReschedule }) {
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const { behind, availableHoursPerDay: sameHours, catchUpHoursPerDay: moreHours } = schedule;

  const reschedule = async (hoursPerDay) => {
    setSaving(true);
    setError(null);
    try {
      await onReschedule(hoursPerDay);
    } catch (e) {
      console.error(e);
      setError(e.response?.data?.message || "Could not reschedule. Please try again.");
      setSaving(false);
    }
  };

  const total = Math.round(behind.reduce((sum, course) => sum + course.missedHours, 0) * 10) / 10;
  return (
    <section
      aria-label="Behind plan"
      className="rounded-3xl p-5 sm:p-8 mb-8 border"
      style={{ backgroundColor: "var(--bg-surface)", borderColor: "#d97706" }}
    >
      <h2 className="font-extrabold text-lg flex items-center gap-2" style={{ color: "var(--text-primary)" }}>
        <History size={18} style={{ color: "#d97706" }} /> You are {hoursText(total)} behind your plan
      </h2>
      <p className="text-[13px] font-medium mt-1" style={{ color: "var(--text-secondary)" }}>
        {behind.map((course) => `${course.courseName}: ${course.missedHours}h`).join(" · ")}. Only time from focus
        sessions counts.
      </p>
      <div className="flex flex-wrap gap-3 mt-5">
        {moreHours > sameHours && (
          <button
            type="button"
            disabled={saving}
            onClick={() => reschedule(moreHours)}
            className="btn-primary px-6 py-3 text-sm font-bold disabled:opacity-60"
          >
            Catch up with {moreHours}h a day
          </button>
        )}
        <button
          type="button"
          disabled={saving}
          onClick={() => reschedule(sameHours)}
          className="px-6 py-3 rounded-xl border text-sm font-bold disabled:opacity-60"
          style={{ borderColor: "var(--border-default)", color: "var(--text-primary)" }}
        >
          Keep {sameHours}h a day and shift time to these subjects
        </button>
      </div>
      {error && <p role="alert" className="text-[13px] font-semibold mt-3 text-red-500">{error}</p>}
    </section>
  );
}
