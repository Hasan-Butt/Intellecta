import { useRef, useState } from "react";
import { useInView, useReducedMotion } from "framer-motion";
import { SCENES } from "../celebrations/scenes";
import Reveal from "./Reveal";

// The same scenes the app plays, with values it really uses.
const CARDS = [
  { event: { type: "STREAK", streakDays: 7 }, title: "Keep a streak", text: "Study on the next day and it grows. Skip one and it starts over." },
  { event: { type: "LEVEL_UP", level: 7 }, title: "Level up", text: "A full pomodoro is 50 XP. Start as a Beginner and work up to Scholar, Expert and Master." },
  {
    event: { type: "BADGE", badge: { displayName: "Early Bird" } },
    title: "Earn badges",
    text: "Early Bird for a session before 8:00, Deep Diver for two hours of deep work, and more to find.",
  },
];

function RewardCard({ event, title, text }) {
  const still = useReducedMotion();
  const card = useRef(null);
  const seen = useInView(card, { once: true, amount: 0.4 });
  const [replay, setReplay] = useState(0);
  const { Scene } = SCENES[event.type];
  return (
    <div ref={card} onPointerEnter={() => setReplay((n) => n + 1)} className="lp-card h-full p-7 text-center">
      <div aria-hidden="true" className="flex h-64 flex-col items-center justify-center">
        {(seen || still) && <Scene key={replay} event={event} still={still} />}
      </div>
      <h3 className="mt-4">{title}</h3>
      <p className="mt-2 text-[var(--text-secondary)]">{text}</p>
    </div>
  );
}

export default function Rewards() {
  return (
    <section id="rewards" className="lp-wrap py-16 lg:py-24">
      <Reveal className="mx-auto max-w-2xl text-center">
        <h2>Progress you can feel</h2>
        <p className="lp-lead mt-4">Your work earns XP. Compare yourself on the leaderboard, or stay anonymous there.</p>
      </Reveal>
      <div className="mt-12 grid gap-6 md:grid-cols-3">
        {CARDS.map((card, i) => <Reveal key={card.title} delay={i * 0.1} className="h-full"><RewardCard {...card} /></Reveal>)}
      </div>
    </section>
  );
}
