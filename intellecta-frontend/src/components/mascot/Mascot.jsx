import { useCallback, useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { motion, useReducedMotion } from "framer-motion";
import { X } from "lucide-react";
import api from "../../services/api";
import { onMascotMode, saveMascotMode } from "../../utils/mascotMode";
import MascotArt from "./MascotArt";
import { contentIn, freeSpots, nearest, walkable } from "./freeSpot";
import { cheerFor, createSpeaker, MASCOT_NAME } from "./lines";

const GREETED_KEY = "intellecta_mascot_greeted";
const HIDDEN_PAGES = ["/attemptquiz"];
// Stays put and only talks when asked, because a timer may be running.
const CALM_PAGES = ["/focus"];

const PEEK = 24;
const BUBBLE_WIDTH = 264;
const WALK_SPEED = 110; // pixels per second
const LOOK_AROUND_MS = 1000; // pages load their content late
const WANDER_EVERY = 15; // looks
const LINE_MS = 10000;
const FACTS_FRESH_MS = 60000;
const DUCK_MS = 300;

const bodySize = () => (window.innerWidth < 640 ? { width: 54, height: 60 } : { width: 72, height: 80 });

/** Where to stand: a spot with room for the whole body, else one to peek out from, else none. */
function findPlace(self, from, wander = false) {
  const { width, height } = bodySize();
  const spotsFor = (tall) => freeSpots(
    contentIn({ left: 0, right: window.innerWidth, top: window.innerHeight - tall, bottom: window.innerHeight }, [self]),
    width, window.innerWidth);
  const standing = spotsFor(height);
  const spots = standing.length ? standing : spotsFor(PEEK);
  if (!spots.length) return { pose: "hidden", left: from };
  // It only walks where nothing is in the way. Anywhere else it ducks and comes up at the new place.
  const path = walkable(spots, from);
  let left = nearest(spots, from);
  if (wander) {
    const far = (spot) => Math.abs(spot - from) >= width;
    const onFoot = path.filter(far);
    const goals = onFoot.length ? onFoot : spots.filter(far);
    left = goals[Math.floor(Math.random() * goals.length)] ?? left;
  }
  return { pose: standing.length ? "standing" : "peeking", left, walk: left !== from && path.includes(left), distance: Math.abs(left - from) };
}

/**
 * The study buddy. `gain` is the XP just earned, and `busy` is true while a celebration is on screen.
 * What it says comes from GET /mascot; the sentences are in lines.js.
 */
export default function Mascot({ gain, busy }) {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const still = useReducedMotion();
  const self = useRef(null);
  const speaker = useRef(null);
  const factsAge = useRef(-Infinity);
  const [facts, setFacts] = useState(null);
  const [mode, setMode] = useState(null);
  const [place, setPlace] = useState(() => ({ pose: "hidden", left: window.innerWidth }));
  const placeNow = useRef(place);
  const [ducked, setDucked] = useState(false);
  const [walking, setWalking] = useState(false);
  const [touched, setTouched] = useState(false);
  const [line, setLine] = useState(null);

  const path = pathname.toLowerCase();
  const calm = CALM_PAGES.includes(path);
  const active = Boolean(facts) && mode === "on" && !HIDDEN_PAGES.includes(path);

  const loadFacts = useCallback(async () => {
    factsAge.current = Date.now();
    try {
      const { data } = await api.get("/mascot");
      setFacts(data);
      setMode((current) => current ?? data.mode);
    } catch (e) {
      factsAge.current = -Infinity; // Only decoration, so stay away quietly and try again on the next page.
    }
  }, []);

  useEffect(() => onMascotMode(setMode), []);

  useEffect(() => {
    if (Date.now() - factsAge.current > FACTS_FRESH_MS) loadFacts();
    setLine(null);
  }, [pathname, loadFacts]);

  const speak = useCallback(() => {
    speaker.current = speaker.current ?? createSpeaker();
    setLine(speaker.current(facts));
  }, [facts]);

  // Says the most important thing once per visit.
  useEffect(() => {
    if (!active || busy || calm || sessionStorage.getItem(GREETED_KEY)) return undefined;
    const timer = setTimeout(() => {
      sessionStorage.setItem(GREETED_KEY, "1");
      speak();
    }, 1500);
    return () => clearTimeout(timer);
  }, [active, busy, calm, speak]);

  useEffect(() => {
    if (!gain) return;
    setLine(cheerFor(gain.xpGained));
    loadFacts();
  }, [gain, loadFacts]);

  useEffect(() => {
    if (!line || touched) return undefined;
    const timer = setTimeout(() => setLine(null), LINE_MS);
    return () => clearTimeout(timer);
  }, [line, touched]);

  const engaged = Boolean(line) || touched;

  // Finds a new place when the page changes, scrolls or resizes, and takes a walk now and then.
  useEffect(() => {
    if (!active || engaged) return undefined;
    let looks = 0;
    let timer;
    const moveTo = (next) => {
      placeNow.current = next;
      setPlace(next);
      setDucked(false);
    };
    const look = (wander) => {
      if (document.hidden) return;
      const { left } = placeNow.current;
      const next = findPlace(self.current, left, wander);
      if (next.left === left || (next.walk && !still)) {
        moveTo(next);
        return;
      }
      setDucked(true);
      clearTimeout(timer);
      timer = setTimeout(() => moveTo({ ...next, walk: false }), DUCK_MS);
    };
    const settle = () => {
      setDucked(true);
      clearTimeout(timer);
      timer = setTimeout(() => moveTo({ ...findPlace(self.current, placeNow.current.left), walk: false }), DUCK_MS + 100);
    };
    settle();
    const rounds = setInterval(() => look(!still && !calm && ++looks % WANDER_EVERY === 0), LOOK_AROUND_MS);
    window.addEventListener("scroll", settle, { capture: true, passive: true });
    window.addEventListener("resize", settle);
    return () => {
      clearTimeout(timer);
      clearInterval(rounds);
      window.removeEventListener("scroll", settle, { capture: true });
      window.removeEventListener("resize", settle);
    };
  }, [active, engaged, calm, still, pathname]);

  // A speech bubble must not follow the student down the page.
  useEffect(() => {
    if (!engaged) return undefined;
    const close = () => {
      setLine(null);
      setTouched(false);
    };
    window.addEventListener("scroll", close, { capture: true, passive: true });
    return () => window.removeEventListener("scroll", close, { capture: true });
  }, [engaged]);

  // A finger leaves no hover behind, so only a mouse or the keyboard holds the bubble open.
  const hold = (e) => setTouched(e.pointerType !== "touch");

  const changeMode = (next) => {
    setLine(null);
    setTouched(false);
    saveMascotMode(next).catch((e) => console.error("Failed to save the mascot setting", e));
  };

  if (!facts || HIDDEN_PAGES.includes(path) || mode === "off") return null;

  if (mode === "mini") {
    return (
      <button
        type="button"
        aria-label={`Bring back ${MASCOT_NAME}, your study buddy`}
        onClick={() => { changeMode("on"); speak(); }}
        className="fixed z-40 right-0 bottom-24 w-7 h-12 overflow-hidden rounded-l-xl border border-r-0 border-[var(--border-default)] bg-[var(--bg-surface)] shadow-md print:hidden"
      >
        <MascotArt className="w-10 max-w-none ml-1" />
      </button>
    );
  }

  const { width, height } = bodySize();
  const pose = engaged ? "standing" : ducked ? "hidden" : place.pose;
  const hiddenPart = { standing: 0, peeking: height - PEEK, hidden: height + 12 }[pose];
  const left = Math.min(Math.max(place.left, 12), window.innerWidth - width - 12);
  const bubbleLeft = Math.min(Math.max(left + width / 2 - BUBBLE_WIDTH / 2, 8), window.innerWidth - BUBBLE_WIDTH - 8);

  return (
    <div ref={self} className="print:hidden">
      <div aria-live="polite" role="status">
        {line && (
          <motion.div
            initial={still ? false : { opacity: 0, scale: 0.8, y: 12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            transition={{ type: "spring", stiffness: 420, damping: 24 }}
            onPointerEnter={hold}
            onPointerLeave={() => setTouched(false)}
            className="fixed z-40 rounded-2xl border-2 border-[var(--border-default)] bg-[var(--bg-surface)] p-4 shadow-xl text-[var(--text-primary)]"
            style={{ width: BUBBLE_WIDTH, left: bubbleLeft, bottom: height + 14 }}
          >
            <span
              aria-hidden="true"
              className="absolute -bottom-[9px] w-4 h-4 rotate-45 border-b-2 border-r-2 border-[var(--border-default)] bg-[var(--bg-surface)]"
              style={{ left: left + width / 2 - bubbleLeft - 8 }}
            />
            <button type="button" aria-label="Close" onClick={() => setLine(null)} className="absolute top-2 right-2 p-1 text-[var(--text-secondary)]">
              <X size={14} />
            </button>
            <p className="pr-4 text-sm font-semibold leading-snug">{line.text}</p>
            {line.action && (
              <button type="button" onClick={() => navigate(line.action.to)} className="btn-primary mt-3 px-4 py-2 text-xs font-bold">
                {line.action.label}
              </button>
            )}
            <div className="mt-3 flex gap-4 text-xs font-bold text-[var(--text-secondary)]">
              <button type="button" onClick={() => changeMode("mini")} className="hover:underline">Minimize</button>
              <button type="button" onClick={() => changeMode("off")} title="You can turn it back on in Settings > Preferences" className="hover:underline">Turn off</button>
            </div>
          </motion.div>
        )}
      </div>

      <motion.div
        className="fixed z-40 left-0 bottom-0 pointer-events-none"
        style={{ width, height }}
        initial={false}
        animate={{ x: left }}
        transition={place.walk && !still ? { type: "tween", ease: "linear", duration: place.distance / WALK_SPEED } : { duration: 0 }}
        onAnimationStart={() => setWalking(place.walk && !still)}
        onAnimationComplete={() => setWalking(false)}
      >
        <motion.button
          type="button"
          aria-label={`${MASCOT_NAME}, your study buddy. Ask for a tip`}
          onClick={speak}
          onPointerEnter={hold}
          onPointerLeave={() => setTouched(false)}
          onFocus={(e) => setTouched(e.target.matches(":focus-visible"))}
          onBlur={() => setTouched(false)}
          initial={false}
          animate={{ y: hiddenPart }}
          whileTap={still ? undefined : { scale: 0.9 }}
          transition={still ? { duration: 0 } : { type: "spring", stiffness: 380, damping: 24 }}
          className="pointer-events-auto block w-full h-full rounded-2xl"
          data-pose={pose}
        >
          <MascotArt mood={line?.mood ?? (touched ? "happy" : "idle")} walking={walking} className="w-full h-full" />
        </motion.button>
      </motion.div>
    </div>
  );
}
