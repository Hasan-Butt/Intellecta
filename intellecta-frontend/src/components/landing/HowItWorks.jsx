import { useEffect, useRef, useState } from "react";
import { motion, useMotionValueEvent, useReducedMotion, useScroll, useSpring, useTransform } from "framer-motion";
import MascotArt from "../mascot/MascotArt";
import Reveal from "./Reveal";

const STEPS = [
  { title: "Add your subjects", text: "Enter your courses, topics and exam dates, or import them from Google Classroom." },
  { title: "Follow your week", text: "Intellecta spreads the work over the days before each exam. Miss a day, and it offers to plan the week again." },
  { title: "Study and collect", text: "Focus sessions and quizzes earn XP. Study every day and your streak grows." },
];

/** The mascot walks along the steps as the page is scrolled. */
function Walk() {
  const still = useReducedMotion();
  const track = useRef(null);
  const { scrollYProgress } = useScroll({ target: track, offset: ["start 0.95", "start 0.3"] });
  const progress = useSpring(scrollYProgress, { stiffness: 90, damping: 22 });
  const left = useTransform(progress, [0, 1], ["0%", "92%"]);
  const [walking, setWalking] = useState(false);
  const stop = useRef();

  useMotionValueEvent(progress, "change", () => {
    setWalking(true);
    clearTimeout(stop.current);
    stop.current = setTimeout(() => setWalking(false), 160);
  });
  useEffect(() => () => clearTimeout(stop.current), []);

  return (
    <div ref={track} aria-hidden="true" className="relative mt-12 pt-[86px]">
      <motion.div className="absolute top-0 w-[8%] min-w-[64px]" style={{ left: still ? "92%" : left }}>
        <MascotArt mood="happy" walking={walking && !still} className="mx-auto h-[86px] w-auto" />
      </motion.div>
      <div className="lp-path"><motion.div style={{ scaleX: still ? 1 : progress }} /></div>
    </div>
  );
}

export default function HowItWorks() {
  return (
    <section id="how-it-works" className="lp-green py-16 lg:py-24">
      <div className="lp-wrap">
        <Reveal className="text-center"><h2>How it works</h2></Reveal>
        <Walk />
        <ol className="mt-8 grid gap-6 md:grid-cols-3">
          {STEPS.map(({ title, text }, i) => (
            <li key={title}>
              <Reveal delay={i * 0.1} className="h-full">
                <div className="lp-card h-full p-7">
                  <span aria-hidden="true" className="font-display text-4xl lp-orange">{i + 1}</span>
                  <h3 className="mt-2">{title}</h3>
                  <p className="mt-2 text-[var(--text-secondary)]">{text}</p>
                </div>
              </Reveal>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}
