import { useEffect, useRef } from "react";
import { motion, useReducedMotion } from "framer-motion";
import Confetti from "./Confetti";
import { SCENES } from "./scenes";

export default function CelebrationOverlay({ event, remaining, onNext, onSkipAll }) {
  const still = useReducedMotion();
  const dialog = useRef(null);
  const nextButton = useRef(null);
  const { Scene, text } = SCENES[event.type];
  const { title, body, tag, eyebrow } = text(event);

  // Give the keyboard back to whatever had it once the last celebration closes.
  useEffect(() => {
    const previous = document.activeElement;
    return () => previous?.focus?.();
  }, []);

  useEffect(() => { nextButton.current?.focus(); }, [event]);

  const handleKeyDown = (e) => {
    if (e.key === "Escape") onNext();
    if (e.key !== "Tab") return;
    const buttons = [...dialog.current.querySelectorAll("button")];
    const next = buttons.indexOf(document.activeElement) + (e.shiftKey ? -1 : 1);
    e.preventDefault();
    buttons[(next + buttons.length) % buttons.length].focus();
  };

  return (
    <div
      data-testid="celebration-backdrop"
      className="fixed inset-0 z-[200] flex items-center justify-center overflow-hidden bg-black/50 p-4"
      onClick={(e) => { if (e.target === e.currentTarget) onNext(); }}
    >
      <motion.div
        // A new key per event replays the entrance for each one in the queue.
        key={`${event.type}-${title}`}
        ref={dialog}
        role="dialog"
        aria-modal="true"
        aria-labelledby="celebration-title"
        aria-describedby="celebration-body"
        onKeyDown={handleKeyDown}
        initial={still ? false : { scale: 0.7, y: 40, opacity: 0 }}
        animate={{ scale: 1, y: 0, opacity: 1 }}
        transition={still ? { duration: 0 } : { type: "spring", stiffness: 280, damping: 20 }}
        className="glass-card relative w-full max-w-sm max-h-full rounded-3xl text-center"
        style={{ background: "var(--bg-surface)" }} // Not see-through like other glass cards.
      >
        {!still && <Confetti />}
        <div className="relative p-8">
          <p className="mb-5 min-h-4 text-xs font-extrabold uppercase tracking-widest text-[var(--primary-accent-text)]">{eyebrow}</p>
          <Scene event={event} still={still} />
          <h2 id="celebration-title" className="mt-6 text-3xl font-extrabold text-[var(--text-primary)]">{title}</h2>
          <p id="celebration-body" className="mt-2 font-medium text-[var(--text-secondary)]">{body}</p>
          {tag && (
            <p className="mt-4 inline-block rounded-full px-4 py-1.5 text-xs font-extrabold uppercase tracking-wider bg-[var(--primary-badge-bg)] text-[var(--primary-badge-text)]">{tag}</p>
          )}
          <button ref={nextButton} type="button" onClick={onNext} className="btn-primary mt-7 w-full justify-center py-3.5 font-bold">
            {remaining > 0 ? "Next" : "Continue"}
          </button>
          {remaining > 0 && (
            <button type="button" onClick={onSkipAll} className="mt-3 w-full py-2 text-sm font-bold text-[var(--text-secondary)]">
              Skip all ({remaining + 1})
            </button>
          )}
        </div>
      </motion.div>
    </div>
  );
}
