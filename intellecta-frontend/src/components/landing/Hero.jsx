import { Component, lazy, Suspense, useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { AnimatePresence, motion, useInView, useReducedMotion } from "framer-motion";
import MascotArt from "../mascot/MascotArt";
import { MASCOT_NAME } from "../mascot/lines";

const HeroScene = lazy(() => import("./HeroScene"));

const GREETING = `Hi, I'm ${MASCOT_NAME}! Click me for a study tip.`;
const TIPS = [
  "Explain it out loud, as if I were the student. Gaps show up fast.",
  "Phone in another room, timer on. 25 minutes is a great start.",
  "Review tomorrow what you learned today. That's when it sticks.",
  "Stuck? Do the easiest topic first and build up speed.",
];

/** The 3D scene is only for large screens with a mouse, and never when motion or data should be saved. */
export function wants3d() {
  if (!window.matchMedia("(min-width: 1024px) and (pointer: fine) and (prefers-reduced-motion: no-preference)").matches) return false;
  if (navigator.connection?.saveData) return false;
  const context = document.createElement("canvas").getContext("webgl2");
  context?.getExtension("WEBGL_lose_context")?.loseContext();
  return Boolean(context);
}

/** If the scene cannot be loaded or drawn, the drawing underneath simply stays. */
class QuietBoundary extends Component {
  state = { failed: false };
  static getDerivedStateFromError() { return { failed: true }; }
  componentDidCatch() { this.props.onFail(); }
  render() { return this.state.failed ? null : this.props.children; }
}

export default function Hero() {
  const still = useReducedMotion();
  const art = useRef(null);
  const visible = useInView(art);
  const [scene, setScene] = useState("off"); // off, loading, ready
  const [tip, setTip] = useState(-1);
  const [mood, setMood] = useState("happy");

  // The page is readable first; the scene follows when the browser has nothing better to do.
  useEffect(() => {
    if (!wants3d()) return undefined;
    const start = () => setScene("loading");
    if (!window.requestIdleCallback) {
      const timer = setTimeout(start, 1200);
      return () => clearTimeout(timer);
    }
    const idle = window.requestIdleCallback(start, { timeout: 3000 });
    return () => window.cancelIdleCallback(idle);
  }, []);

  useEffect(() => {
    if (mood !== "cheering") return undefined;
    const timer = setTimeout(() => setMood("happy"), 1300);
    return () => clearTimeout(timer);
  }, [mood, tip]);

  const nextTip = () => {
    setTip((current) => (current + 1) % TIPS.length);
    setMood("cheering");
  };

  return (
    <section className="lp-wrap grid items-center gap-10 pt-10 pb-20 lg:grid-cols-[1.05fr_0.95fr] lg:pt-14 lg:pb-28">
      <div className="text-center lg:text-left">
        <h1>
          Study a little. <span className="lp-orange">Every day.</span> Watch it add up.
        </h1>
        <p className="lp-lead mt-6 mx-auto lg:mx-0 max-w-xl">
          Intellecta plans your week around your exams, times your focus sessions and brings topics back before you forget them.
          You collect XP, streaks and badges on the way.
        </p>
        <div className="mt-9 flex flex-wrap justify-center lg:justify-start gap-4">
          <Link to="/signup" className="lp-btn lp-btn-main lp-btn-big">Sign up for free</Link>
          <Link to="/login" className="lp-btn lp-btn-plain lp-btn-big">Log in</Link>
        </div>
      </div>

      <div>
        <div aria-live="polite" className="mx-auto max-w-[360px]">
          <AnimatePresence mode="wait" initial={false}>
            <motion.p
              key={tip}
              initial={still ? false : { opacity: 0, scale: 0.85, y: 10 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={still ? undefined : { opacity: 0, scale: 0.9 }}
              transition={{ duration: 0.18 }}
              className="lp-card relative flex min-h-[76px] items-center justify-center px-6 py-4 text-center font-bold"
            >
              {tip < 0 ? GREETING : TIPS[tip]}
              <span aria-hidden="true" className="absolute -bottom-2.5 left-1/2 h-5 w-5 -translate-x-1/2 rotate-45 bg-[var(--bg-surface)] shadow-[3px_4px_0_0_var(--edge)]" />
            </motion.p>
          </AnimatePresence>
        </div>
        <button ref={art} type="button" onClick={nextTip} aria-label={`Ask ${MASCOT_NAME} for a study tip`} className="lp-hero-art block">
          <span className="lp-hero-disc" />
          <MascotArt
            mood={mood}
            className={`absolute inset-[16%] h-[68%] w-[68%] transition-opacity duration-300 ${scene === "ready" ? "opacity-0" : ""}`}
          />
          {scene !== "off" && (
            <QuietBoundary onFail={() => setScene("off")}>
              <Suspense fallback={null}>
                <HeroScene playing={visible} cheer={tip} onReady={() => setScene("ready")} />
              </Suspense>
            </QuietBoundary>
          )}
        </button>
      </div>
    </section>
  );
}
