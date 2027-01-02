import { Link } from "react-router-dom";
import "../styles/home.css";
import "../components/landing/landing.css";
import LandingNav, { Brand, SECTIONS } from "../components/landing/LandingNav";
import Hero from "../components/landing/Hero";
import Features from "../components/landing/Features";
import HowItWorks from "../components/landing/HowItWorks";
import Rewards from "../components/landing/Rewards";
import Reveal from "../components/landing/Reveal";
import MascotArt from "../components/mascot/MascotArt";

function SignUp() {
  return (
    <section className="lp-wrap pb-20 pt-4 lg:pb-28">
      <Reveal>
        <div className="lp-card grid items-center gap-8 px-8 py-12 text-center md:grid-cols-[auto_1fr] md:px-14 md:text-left">
          <MascotArt mood="cheering" className="mx-auto h-44 w-auto pt-4" />
          <div>
            <h2>Ready for day one?</h2>
            <p className="lp-lead mt-3">Create an account, add your first exam and start a session.</p>
            <div className="mt-7 flex flex-wrap justify-center gap-4 md:justify-start">
              <Link to="/signup" className="lp-btn lp-btn-main lp-btn-big">Create your account</Link>
              <Link to="/login" className="lp-btn lp-btn-plain lp-btn-big">I have an account</Link>
            </div>
          </div>
        </div>
      </Reveal>
    </section>
  );
}

const APP_LINKS = [
  { label: "Coverage Tracker", to: "/coverage" },
  { label: "Focus Sessions", to: "/focus" },
  { label: "Study Schedule", to: "/schedule" },
  { label: "Notes", to: "/notes" },
  { label: "Quizzes", to: "/quiz" },
  { label: "Leaderboard", to: "/leaderboard" },
];

function Footer() {
  return (
    <footer className="border-t-2 border-[var(--border-default)] py-10">
      <div className="lp-wrap flex flex-wrap items-start justify-between gap-8">
        <Brand />
        <nav aria-label="Footer" className="flex max-w-xl flex-wrap gap-x-6 gap-y-3 font-semibold text-[var(--text-secondary)]">
          {APP_LINKS.map(({ label, to }) => <Link key={to} to={to} className="hover:underline">{label}</Link>)}
          {SECTIONS.map(({ label, id }) => <a key={id} href={`#${id}`} className="hover:underline">{label}</a>)}
        </nav>
        <p className="w-full text-sm text-[var(--text-muted)]">© 2026 Intellecta</p>
      </div>
    </footer>
  );
}

/** The public front page. It always wears the playful theme, whatever theme the visitor uses inside the app. */
export default function HomePage() {
  return (
    <div className="playful lp">
      <LandingNav />
      <main>
        <Hero />
        <Features />
        <HowItWorks />
        <Rewards />
        <SignUp />
      </main>
      <Footer />
    </div>
  );
}
