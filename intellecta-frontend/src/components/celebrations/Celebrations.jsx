import { useCallback, useEffect, useRef, useState } from "react";
import { Outlet, useLocation } from "react-router-dom";
import { AnimatePresence } from "framer-motion";
import api from "../../services/api";
import { getUserId } from "../../utils/auth";
import { onProgress } from "../../utils/celebrations";
import CelebrationOverlay from "./CelebrationOverlay";
import XpToast from "./XpToast";
import Mascot from "../mascot/Mascot";

// Nothing may cover a page where the clock is running.
const QUIET_PAGES = ["/attemptquiz"];
const isQuiet = (path) => QUIET_PAGES.includes(path.toLowerCase());

/**
 * Wraps the student pages and plays new streaks, level ups, badges and XP gains.
 * The server hands out each one only once, so a reload or a second tab cannot repeat it.
 */
export default function Celebrations() {
  const { pathname } = useLocation();
  const path = useRef(pathname);
  const due = useRef(true);
  const asking = useRef(false);
  const [events, setEvents] = useState([]);
  const [gain, setGain] = useState(null);

  const claim = useCallback(async () => {
    if (asking.current) return;
    asking.current = true;
    try {
      // Progress announced while a request is on its way needs another one.
      while (due.current && !isQuiet(path.current)) {
        due.current = false;
        const { data } = await api.post(`/users/${getUserId()}/celebrations/claim`);
        if (data.events?.length) setEvents((waiting) => [...waiting, ...data.events]);
        if (data.xpGained > 0) {
          setGain(data);
          window.dispatchEvent(new Event("userDataUpdated"));
        }
      }
    } catch (e) {
      // Never worth interrupting the student for. The server keeps the events, so try again on the next page.
      due.current = true;
    } finally {
      asking.current = false;
    }
  }, []);

  useEffect(() => {
    path.current = pathname;
    claim();
  }, [pathname, claim]);

  useEffect(() => onProgress(({ onNextPage }) => {
    due.current = true;
    if (!onNextPage) claim();
  }), [claim]);

  const shownGain = events.length === 0 ? gain : null;
  const closeToast = useCallback(() => setGain(null), []);

  return (
    <>
      <Outlet />
      <AnimatePresence>
        {shownGain && <XpToast key={gain.xp} gain={gain} onClose={closeToast} />}
      </AnimatePresence>
      <Mascot gain={shownGain} busy={events.length > 0} />
      {events.length > 0 && (
        <CelebrationOverlay
          event={events[0]}
          remaining={events.length - 1}
          onNext={() => setEvents((waiting) => waiting.slice(1))}
          onSkipAll={() => setEvents([])}
        />
      )}
    </>
  );
}
