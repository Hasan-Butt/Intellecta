import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import logo from "../../assets/intellectaLogo.jpeg";

export const SECTIONS = [
  { label: "Features", id: "features" },
  { label: "How it works", id: "how-it-works" },
  { label: "Rewards", id: "rewards" },
];

export const Brand = () => (
  <Link to="/" aria-label="Intellecta" className="flex items-center gap-2.5">
    <img src={logo} alt="" width="44" height="44" className="rounded-xl" />
    <span className="hidden sm:inline font-display text-2xl">Intellecta</span>
  </Link>
);

export default function LandingNav() {
  const [scrolled, setScrolled] = useState(false);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  return (
    <header className="lp-nav" data-scrolled={scrolled}>
      <div className="lp-wrap flex h-[76px] items-center justify-between gap-4">
        <Brand />
        <nav aria-label="Page sections" className="hidden md:flex gap-8">
          {SECTIONS.map(({ label, id }) => <a key={id} href={`#${id}`}>{label}</a>)}
        </nav>
        <div className="flex gap-3">
          <Link to="/login" className="lp-btn lp-btn-plain">Log in</Link>
          <Link to="/signup" className="lp-btn lp-btn-main">Sign up</Link>
        </div>
      </div>
    </header>
  );
}
