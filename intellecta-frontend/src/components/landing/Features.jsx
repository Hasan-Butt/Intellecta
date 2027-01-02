import { BellRing, CalendarSync, ClipboardCheck, FolderOpen, PlayCircle, Smartphone } from "lucide-react";
import Reveal from "./Reveal";
import suggestion from "../../assets/landing/suggestion.webp";
import coverage from "../../assets/landing/coverage.webp";
import focus from "../../assets/landing/focus.webp";
import review from "../../assets/landing/review.webp";

const MAIN = [
  {
    title: "Know what to study next",
    text: "Press one button and get one topic, with the reasons: how close the exam is, how much you have covered and which reviews are waiting.",
    image: suggestion,
    alt: "The dashboard suggests a topic and lists the reasons for it",
  },
  {
    title: "Focus sessions that count",
    text: "Set the timer and start. Note what distracted you, and see over time what gets in your way. Every minute earns XP.",
    image: focus,
    alt: "The focus session page with its timer",
  },
  {
    title: "See what is left before the exam",
    text: "The coverage tracker lists every topic of a subject with its status, next to a countdown to each exam. Have a course outline as a PDF? AI can suggest the topics, and you check them.",
    image: coverage,
    alt: "The coverage tracker with the status of every physics topic",
  },
  {
    title: "Review before you forget",
    text: "Notes and learned topics come back after 1, 3, 7 and 14 days. Press Got it and they wait longer. Press Forgot and they start again.",
    image: review,
    alt: "A review card with the buttons Got it and Forgot",
  },
];

const MORE = [
  { Icon: ClipboardCheck, title: "Quizzes", text: "Take quizzes from your teachers, or turn a note into a practice quiz." },
  { Icon: CalendarSync, title: "Google Classroom", text: "Import your classes and due dates. Access is read-only." },
  { Icon: FolderOpen, title: "Subject folders", text: "Keep notes and files together, one folder per subject." },
  { Icon: PlayCircle, title: "Video lectures", text: "Watch lectures and pick up where you stopped." },
  { Icon: BellRing, title: "One reminder a day", text: "Today's study blocks, reviews and exams, at the time you choose." },
  { Icon: Smartphone, title: "On your phone", text: "Install Intellecta from the browser, like an app." },
];

export default function Features() {
  return (
    <section id="features" className="lp-wrap py-16 lg:py-24">
      <Reveal className="mx-auto max-w-2xl text-center">
        <h2>Everything for the next exam, in one place</h2>
      </Reveal>

      <div className="mt-14 space-y-16 lg:mt-20 lg:space-y-24">
        {MAIN.map(({ title, text, image, alt }, i) => (
          <article key={title} className={`grid items-center gap-8 lg:gap-14 ${i % 2 ? "lg:grid-cols-[1.2fr_0.8fr]" : "lg:grid-cols-[0.8fr_1.2fr]"}`}>
            <Reveal className={i % 2 ? "lg:order-2" : ""}>
              <h3>{title}</h3>
              <p className="lp-lead mt-3">{text}</p>
            </Reveal>
            <Reveal delay={0.08}>
              <div className="lp-card lp-card-lift overflow-hidden p-2.5">
                <img src={image} alt={alt} width="1400" height="875" loading="lazy" decoding="async" className="block h-auto w-full rounded-[20px]" />
              </div>
            </Reveal>
          </article>
        ))}
      </div>
      <p className="mt-8 text-center text-sm text-[var(--text-muted)]">Pictures of the real app, with sample data.</p>

      <ul className="mt-14 grid gap-6 sm:grid-cols-2 lg:mt-20 lg:grid-cols-3">
        {MORE.map(({ Icon, title, text }, i) => (
          <li key={title}>
            <Reveal delay={(i % 3) * 0.07} className="h-full">
              <div className="lp-card lp-card-lift flex h-full items-start gap-4 p-6">
                <Icon size={30} strokeWidth={2.4} aria-hidden="true" className="mt-0.5 shrink-0 text-[var(--primary-accent-text)]" />
                <div>
                  <h3 className="!text-xl">{title}</h3>
                  <p className="mt-1 text-[var(--text-secondary)]">{text}</p>
                </div>
              </div>
            </Reveal>
          </li>
        ))}
      </ul>
    </section>
  );
}
