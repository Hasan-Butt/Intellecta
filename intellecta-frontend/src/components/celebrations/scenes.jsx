import { useState } from "react";
import { motion } from "framer-motion";
import { Trophy } from "lucide-react";

const pop = (still, delay = 0) =>
  still ? {} : {
    initial: { scale: 0, rotate: -12 },
    animate: { scale: 1, rotate: 0 },
    transition: { type: "spring", stiffness: 300, damping: 14, delay },
  };

const Flame = () => (
  <svg viewBox="0 0 100 120" className="w-36 h-44" aria-hidden="true">
    <path d="M52 4c4 20 34 34 34 68a36 36 0 0 1-72 2c-1-17 9-26 14-37 4 5 5 9 6 14C44 40 52 26 52 4Z" fill="#FF7F0A" stroke="#1B2440" strokeWidth="5" strokeLinejoin="round" />
    <path d="M51 50c3 13 17 18 17 36a18 18 0 0 1-36 1c0-10 6-14 9-21 3 3 3 5 4 8 4-7 6-14 6-24Z" fill="#FFD23F" />
  </svg>
);

const weekdays = () =>
  Array.from({ length: 7 }, (_, i) => {
    const day = new Date();
    day.setDate(day.getDate() - (6 - i));
    return day.toLocaleDateString("en", { weekday: "short" });
  });

function Streak({ event: { streakDays }, still }) {
  return (
    <>
      <motion.div {...pop(still)} className="relative flex justify-center">
        <div className="animate-fire"><Flame /></div>
        <span className="absolute bottom-4 text-4xl font-black text-[#1B2440]">{streakDays}</span>
      </motion.div>
      <ol className="mt-6 flex justify-center gap-2" aria-label={`Studied on the last ${Math.min(streakDays, 7)} of 7 days`}>
        {weekdays().map((day, i) => {
          const studied = i >= 7 - streakDays;
          return (
            <li key={day} className="flex flex-col items-center gap-1 text-[10px] font-bold text-[var(--text-secondary)]">
              <motion.span
                {...(studied ? pop(still, 0.25 + i * 0.07) : {})}
                className={`w-7 h-7 rounded-full border-2 ${studied ? "bg-[#FF7F0A] border-[#C25700]" : "border-[var(--border-default)]"}`}
              />
              {day}
            </li>
          );
        })}
      </ol>
    </>
  );
}

const RING = 2 * Math.PI * 54;

function LevelUp({ event: { level }, still }) {
  return (
    <div className="relative mx-auto w-40 h-40">
      <svg viewBox="0 0 120 120" className="absolute inset-0 -rotate-90" aria-hidden="true">
        <circle cx="60" cy="60" r="54" fill="none" strokeWidth="9" stroke="var(--primary-accent-soft)" />
        <motion.circle
          cx="60" cy="60" r="54" fill="none" strokeWidth="9" strokeLinecap="round" stroke="var(--color-teal)"
          strokeDasharray={RING}
          initial={{ strokeDashoffset: still ? 0 : RING }}
          animate={{ strokeDashoffset: 0 }}
          transition={{ duration: still ? 0 : 0.8, ease: "easeInOut" }}
        />
      </svg>
      <motion.div
        {...pop(still, 0.55)}
        className="level-up absolute inset-5 rounded-full flex items-center justify-center bg-[var(--primary-accent)] text-[var(--on-brand)] text-5xl font-black"
      >
        {level}
      </motion.div>
    </div>
  );
}

function Badge({ event: { badge }, still }) {
  const [broken, setBroken] = useState(false);
  return (
    <motion.div
      {...(still ? {} : {
        initial: { rotateY: 180, scale: 0.4 },
        animate: { rotateY: 0, scale: 1 },
        transition: { type: "spring", stiffness: 120, damping: 12 },
      })}
      className="badge-glow w-36 h-36"
    >
      {badge.imageUrl && !broken ? (
        <img src={badge.imageUrl} alt="" onError={() => setBroken(true)} className="w-full h-full rounded-full object-cover" />
      ) : (
        <Trophy size={64} aria-hidden="true" className="text-[var(--primary-accent-text)]" />
      )}
    </motion.div>
  );
}

const streakText = (days) => {
  if (days === 1) return ["Streak started!", "Study again tomorrow to keep it going."];
  if (days % 7 === 0) return [`${days}-day streak!`, days === 7 ? "A full week without a gap." : `That is ${days / 7} full weeks without a gap.`];
  return [`${days}-day streak!`, `You studied ${days} days in a row.`];
};

/** What each kind of event looks like and says. */
export const SCENES = {
  STREAK: {
    Scene: Streak,
    text: ({ streakDays }) => { const [title, body] = streakText(streakDays); return { title, body }; },
  },
  LEVEL_UP: {
    Scene: LevelUp,
    text: ({ level, levelTitle }) => ({ title: "Level up!", body: `You reached level ${level}.`, tag: levelTitle }),
  },
  BADGE: {
    Scene: Badge,
    text: ({ badge }) => ({ title: badge.displayName, body: badge.description, tag: badge.rarity, eyebrow: "Badge unlocked" }),
  },
};
