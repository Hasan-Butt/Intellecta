import { useEffect } from "react";
import { motion, useReducedMotion } from "framer-motion";
import { X, Zap } from "lucide-react";
import { calculateLevel, xpProgressPct } from "../../utils/levels";

const VISIBLE_MS = 5000;

/** Small "+50 XP" note with the level bar filling up. Goes away by itself. */
export default function XpToast({ gain, onClose }) {
  const still = useReducedMotion();
  const { xpGained, xp, level } = gain;
  const before = xp - xpGained;
  // After a level up the bar starts empty, because it shows the new level.
  const from = calculateLevel(before) < level ? 0 : xpProgressPct(before, level);
  const to = xpProgressPct(xp, level);

  useEffect(() => {
    const timer = setTimeout(onClose, VISIBLE_MS);
    return () => clearTimeout(timer);
  }, [onClose]);

  return (
    <motion.div
      role="status"
      initial={still ? { opacity: 0 } : { opacity: 0, y: -24, scale: 0.9 }}
      animate={still ? { opacity: 1 } : { opacity: 1, y: 0, scale: 1 }}
      exit={{ opacity: 0 }}
      transition={still ? { duration: 0 } : { type: "spring", stiffness: 420, damping: 22 }}
      className="fixed z-[210] top-[72px] right-4 w-60 rounded-2xl border border-[var(--border-default)] bg-[var(--bg-surface)] text-[var(--text-primary)] p-4 shadow-xl"
    >
      <div className="flex items-center gap-2 mb-2">
        <Zap size={18} aria-hidden="true" className="text-[var(--primary-accent-text)]" fill="currentColor" />
        <p className="font-extrabold">+{xpGained} XP</p>
        <p className="ml-auto text-xs font-bold text-[var(--text-secondary)]">Level {level}</p>
        <button type="button" aria-label="Dismiss" onClick={onClose} className="-m-1 p-1 text-[var(--text-secondary)]">
          <X size={14} />
        </button>
      </div>
      <div className="xp-track h-2 rounded-full overflow-hidden" aria-hidden="true">
        <motion.div
          className="xp-fill"
          initial={{ width: `${still ? to : from}%` }}
          animate={{ width: `${to}%` }}
          transition={{ duration: still ? 0 : 0.9, delay: still ? 0 : 0.35, ease: "easeOut" }}
        />
      </div>
    </motion.div>
  );
}
