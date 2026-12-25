import React, { useState, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import Navbar from "../../components/dashboard/Navbar";
import Sidebar from "../../components/dashboard/StudentSidebar";
import { getReviewQueue, recordReview } from "../../services/reviewService";

/* ─── Inline styles for 3-D flip ──────────────────────────────────── */
const styles = `
  .lr-scene {
    perspective: 1200px;
    width: 100%;
    max-width: 680px;
  }
  .lr-card {
    position: relative;
    width: 100%;
    min-height: 360px;
    transform-style: preserve-3d;
    transition: transform 0.65s cubic-bezier(0.4, 0.2, 0.2, 1);
    cursor: pointer;
  }
  .lr-card.flipped {
    transform: rotateY(180deg);
    cursor: default;
  }
  .lr-face {
    position: absolute;
    inset: 0;
    backface-visibility: hidden;
    -webkit-backface-visibility: hidden;
    border-radius: 28px;
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }
  .lr-back {
    transform: rotateY(180deg);
  }
  /* Rich HTML content inside card back */
  .lr-content img {
    max-width: 100%;
    border-radius: 12px;
    margin: 8px 0;
    display: block;
  }
  .lr-content b, .lr-content strong { font-weight: 700; }
  .lr-content i, .lr-content em { font-style: italic; }
  .lr-content br { display: block; margin: 2px 0; }

  @keyframes lr-float {
    0%, 100% { transform: translateY(0); }
    50% { transform: translateY(-8px); }
  }
  @keyframes lr-pulse-ring {
    0% { box-shadow: 0 0 0 0 rgb(var(--brand-570)/0.35); }
    70% { box-shadow: 0 0 0 14px rgb(var(--brand-570)/0); }
    100% { box-shadow: 0 0 0 0 rgb(var(--brand-570)/0); }
  }
  @keyframes lr-confetti {
    0%   { transform: translateY(0) rotate(0deg);   opacity: 1; }
    100% { transform: translateY(80px) rotate(720deg); opacity: 0; }
  }
  .lr-confetti-dot {
    position: absolute;
    width: 10px;
    height: 10px;
    border-radius: 50%;
    animation: lr-confetti 1.2s ease-out forwards;
  }
`;

/* ─── Card-number badge colours (cycles) ─────────────────────────── */
const ACCENT_COLORS = [
  { from: "var(--brand-570)", to: "var(--brand-360)" },
  { from: "14 165 233", to: "56 189 248" },
  { from: "16 185 129", to: "52 211 153" },
  { from: "245 158 11", to: "251 191 36" },
  { from: "236 72 153", to: "244 114 182" },
].map(({ from, to }) => ({
  from: `rgb(${from})`,
  to: `rgb(${to})`,
  fade: (alpha) => `rgb(${from}/${alpha})`,
}));

/* ─── Confetti burst ────────────────────────────────────────────── */
function ConfettiBurst() {
  const dots = Array.from({ length: 14 }, (_, i) => ({
    color: ["rgb(var(--brand-570))", "rgb(var(--brand-360))", "#f59e0b", "#10b981", "#ec4899", "#0ea5e9"][i % 6],
    left: `${10 + i * 6}%`,
    delay: `${(i * 0.07).toFixed(2)}s`,
    size: `${8 + (i % 3) * 4}px`,
  }));
  return (
    <div style={{ position: "absolute", inset: 0, pointerEvents: "none", overflow: "hidden" }}>
      {dots.map((d, i) => (
        <div
          key={i}
          className="lr-confetti-dot"
          style={{
            background: d.color,
            left: d.left,
            top: "30%",
            width: d.size,
            height: d.size,
            animationDelay: d.delay,
          }}
        />
      ))}
    </div>
  );
}

export default function LightReview() {
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [reviewQueue, setReviewQueue] = useState([]);
  const [currentIndex, setCurrentIndex] = useState(0);
  const [isFlipped, setIsFlipped] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const [loadFailed, setLoadFailed] = useState(false);
  const [nextDueOn, setNextDueOn] = useState(null);
  const [showConfetti, setShowConfetti] = useState(false);

  useEffect(() => {
    const fetchQueue = async () => {
      try {
        const res = await getReviewQueue();
        setReviewQueue(res.data?.due || []);
        setNextDueOn(res.data?.nextDueOn || null);
      } catch (err) {
        console.error("Failed to load review queue:", err);
        setError("Could not load your review queue. Please try again later.");
        setLoadFailed(true);
      } finally {
        setLoading(false);
      }
    };
    fetchQueue();
  }, []);

  const handleFlip = () => {
    if (!isFlipped) setIsFlipped(true);
  };

  const handleReviewLater = () => {
    setIsFlipped(false);
    setTimeout(() => setCurrentIndex(prev => prev + 1), 150);
  };

  const handleAnswer = async (remembered) => {
    const item = reviewQueue[currentIndex];
    if (!item || saving) return;
    setSaving(true);
    setError(null);
    try {
      const res = await recordReview(item, remembered);
      const due = res.data?.nextDueOn;
      if (due) setNextDueOn((prev) => (prev && prev < due ? prev : due));
    } catch (err) {
      console.error("Failed to save review:", err);
      setError("Your answer was not saved. Please try again.");
      return;
    } finally {
      setSaving(false);
    }
    const newQueue = reviewQueue.filter(i => i !== item);
    setIsFlipped(false);
    setTimeout(() => {
      setReviewQueue(newQueue);
      if (newQueue.length === 0) setShowConfetti(true);
    }, 350);
  };

  const currentItem = reviewQueue[currentIndex];
  const skipped = reviewQueue.length; // only shown once the queue is finished
  const isFinished = !loading && (reviewQueue.length === 0 || currentIndex >= reviewQueue.length);
  const accent = ACCENT_COLORS[currentIndex % ACCENT_COLORS.length];
  const progressPct = reviewQueue.length > 0 ? (currentIndex / reviewQueue.length) * 100 : 0;

  return (
    <div className="flex-1 flex flex-col min-w-0">
      <style>{styles}</style>
      <Navbar />
      <div
        className="bg-[var(--bg-page)] text-[var(--text-primary)]"
        style={{
          minHeight: "100vh",
          display: "flex",
          width: "100%",
        }}
      >
        <Sidebar />
        <main
          style={{
            flex: 1,
            display: "flex",
            flexDirection: "column",
            alignItems: "center",
            padding: "2.5rem 3rem",
            gap: "2rem",
          }}
        >
          {/* ── Header ─────────────────────────────────────────── */}
          <div style={{ width: "100%", maxWidth: 680, display: "flex", alignItems: "center", justifyContent: "space-between" }}>
            <div>
              <h1
                style={{
                  fontFamily: "'Manrope', sans-serif",
                  fontWeight: 800,
                  fontSize: "2rem",
                  letterSpacing: "-0.04em",
                  color: "var(--text-primary)",
                  lineHeight: 1.1,
                }}
              >
                Light Review
              </h1>
              <p style={{ color: "var(--text-secondary)", fontSize: 13, marginTop: 4 }}>
                Flip each card and try to recall it. Cards you remember come back after 1, 3, 7 and 14 days.
              </p>
            </div>
            <button
              onClick={() => navigate("/studentDashboard")}
              style={{
                display: "flex",
                alignItems: "center",
                gap: 6,
                color: "var(--primary-accent-text)",
                fontWeight: 700,
                fontSize: 13,
                background: "var(--primary-accent-subtle)",
                border: "none",
                borderRadius: 12,
                padding: "8px 14px",
                cursor: "pointer",
              }}
            >
              ← Dashboard
            </button>
          </div>

          {error && (
            <p role="alert" style={{ width: "100%", maxWidth: 680, color: "#ba1a1a", fontWeight: 600, fontSize: 13 }}>
              {error}
            </p>
          )}

          {/* ── Loading ─────────────────────────────────────────── */}
          {loading ? (
            <div
              className="neu"
              style={{
                width: "100%",
                maxWidth: 680,
                minHeight: 360,
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
                flexDirection: "column",
                gap: 16,
              }}
            >
              <div
                style={{
                  width: 48,
                  height: 48,
                  borderRadius: "50%",
                  border: "4px solid rgb(var(--brand-60))",
                  borderTopColor: "rgb(var(--brand-570))",
                  animation: "spin 0.9s linear infinite",
                }}
              />
              <p style={{ color: "var(--chart-label)", fontWeight: 600 }}>Loading flashcards…</p>
              <style>{`@keyframes spin{to{transform:rotate(360deg)}}`}</style>
            </div>

          ) : loadFailed ? null : isFinished ? (
            /* ── All done ────────────────────────────────────────── */
            <div
              className="neu"
              style={{
                width: "100%",
                maxWidth: 680,
                padding: "4rem 3rem",
                display: "flex",
                flexDirection: "column",
                alignItems: "center",
                textAlign: "center",
                gap: 24,
                position: "relative",
                overflow: "hidden",
              }}
            >
              {showConfetti && <ConfettiBurst />}
              <div
                style={{
                  width: 96,
                  height: 96,
                  borderRadius: "50%",
                  background: "linear-gradient(135deg,rgb(var(--brand-570)),rgb(var(--brand-360)))",
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "center",
                  fontSize: 40,
                  boxShadow: "0 12px 36px rgb(var(--brand-570)/0.3)",
                  animation: "lr-float 3s ease-in-out infinite",
                }}
              >
                🎉
              </div>
              <div>
                <h2
                  style={{
                    fontFamily: "'Manrope',sans-serif",
                    fontWeight: 800,
                    fontSize: "1.8rem",
                    color: "var(--text-primary)",
                    marginBottom: 8,
                  }}
                >
                  {skipped > 0 ? "Done for now" : "All caught up!"}
                </h2>
                <p style={{ color: "#6b7280", fontSize: 15, lineHeight: 1.6 }}>
                  {nextDueOn
                    ? `Your next review is on ${new Date(`${nextDueOn}T00:00`).toLocaleDateString()}.`
                    : "Flag a note, or mark a coverage topic as Reviewed, to plan its reviews."}
                </p>
              </div>
              <button
                onClick={() => navigate("/studentDashboard")}
                className="btn-primary"
                style={{
                  marginTop: 8,
                  padding: "14px 36px",
                  fontWeight: 700,
                  fontSize: 15,
                  animation: "lr-pulse-ring 2.5s ease-in-out infinite",
                }}
              >
                Return to Dashboard
              </button>
            </div>

          ) : (
            <div
              style={{
                width: "100%",
                maxWidth: 680,
                display: "flex",
                flexDirection: "column",
                gap: 20,
              }}
            >
              {/* ── Progress row ──────────────────────────────────── */}
              <div style={{ display: "flex", alignItems: "center", gap: 16 }}>
                <span
                  style={{
                    background: `linear-gradient(135deg,${accent.from},${accent.to})`,
                    color: "var(--on-brand)",
                    fontWeight: 800,
                    fontSize: 11,
                    padding: "4px 12px",
                    borderRadius: 100,
                    letterSpacing: "0.06em",
                    flexShrink: 0,
                    boxShadow: `0 4px 12px ${accent.fade(0.267)}`,
                  }}
                >
                  {currentIndex + 1} / {reviewQueue.length}
                </span>
                <div
                  style={{
                    flex: 1,
                    height: 6,
                    background: "rgb(var(--brand-570)/0.12)",
                    borderRadius: 100,
                    overflow: "hidden",
                  }}
                >
                  <div
                    style={{
                      height: "100%",
                      width: `${progressPct}%`,
                      background: `linear-gradient(90deg,${accent.from},${accent.to})`,
                      borderRadius: 100,
                      transition: "width 0.5s cubic-bezier(0.4,0,0.2,1)",
                    }}
                  />
                </div>
                <span
                  style={{
                    fontSize: 11,
                    color: "var(--chart-label)",
                    fontWeight: 600,
                    flexShrink: 0,
                  }}
                >
                  {reviewQueue.length - currentIndex - 1} remaining
                </span>
              </div>

              {/* ── 3-D Flashcard ────────────────────────────────── */}
              <div className="lr-scene" style={{ alignSelf: "center" }}>
                <div
                  className={`lr-card ${isFlipped ? "flipped" : ""}`}
                  onClick={handleFlip}
                >
                  {/* FRONT */}
                  <div
                    className="lr-face"
                    style={{
                      background: `linear-gradient(145deg, ${accent.from}, ${accent.to})`,
                      justifyContent: "center",
                      alignItems: "center",
                      padding: "3rem 2.5rem",
                      boxShadow: `0 24px 60px ${accent.fade(0.267)}`,
                    }}
                  >
                    {/* Decorative orbs */}
                    <div
                      style={{
                        position: "absolute",
                        top: -40,
                        right: -40,
                        width: 160,
                        height: 160,
                        borderRadius: "50%",
                        background: "rgba(255,255,255,0.1)",
                        pointerEvents: "none",
                      }}
                    />
                    <div
                      style={{
                        position: "absolute",
                        bottom: -30,
                        left: -30,
                        width: 120,
                        height: 120,
                        borderRadius: "50%",
                        background: "rgba(255,255,255,0.07)",
                        pointerEvents: "none",
                      }}
                    />

                    {/* Card number top-right */}
                    <span
                      style={{
                        position: "absolute",
                        top: 20,
                        right: 24,
                        fontSize: 11,
                        fontWeight: 800,
                        color: "color-mix(in srgb, var(--on-brand) 50%, transparent)",
                        letterSpacing: "0.06em",
                        fontFamily: "'Manrope',sans-serif",
                      }}
                    >
                      #{currentIndex + 1}
                    </span>

                    {/* Flashcard icon top-left */}
                    <span
                      style={{
                        position: "absolute",
                        top: 20,
                        left: 24,
                        fontSize: 18,
                        opacity: 0.6,
                      }}
                    >
                      🗂️
                    </span>

                    {/* Title */}
                    <h2
                      style={{
                        color: "var(--on-brand)",
                        fontFamily: "'Manrope',sans-serif",
                        fontWeight: 800,
                        fontSize: "clamp(1.4rem, 3vw, 2rem)",
                        textAlign: "center",
                        lineHeight: 1.25,
                        letterSpacing: "-0.02em",
                        marginBottom: 24,
                        textShadow: "0 2px 12px rgba(0,0,0,0.15)",
                        position: "relative",
                        zIndex: 1,
                      }}
                    >
                      {currentItem?.title}
                    </h2>

                    <p style={{ color: "color-mix(in srgb, var(--on-brand) 85%, transparent)", fontSize: 13, fontWeight: 600, marginBottom: 20, position: "relative", zIndex: 1 }}>
                      {currentItem?.subtitle}
                    </p>

                    {/* Click hint */}
                    <div
                      style={{
                        display: "flex",
                        alignItems: "center",
                        gap: 8,
                        background: "rgba(255,255,255,0.18)",
                        backdropFilter: "blur(8px)",
                        borderRadius: 100,
                        padding: "8px 20px",
                        position: "relative",
                        zIndex: 1,
                      }}
                    >
                      <span style={{ fontSize: 14, opacity: 0.9 }}>👆</span>
                      <span
                        style={{
                          color: "color-mix(in srgb, var(--on-brand) 90%, transparent)",
                          fontSize: 12,
                          fontWeight: 700,
                          letterSpacing: "0.04em",
                        }}
                      >
                        Tap to reveal
                      </span>
                    </div>
                  </div>

                  {/* BACK */}
                  <div
                    className="lr-face lr-back"
                    style={{
                      background: "var(--bg-surface)",
                      backdropFilter: "blur(20px)",
                      boxShadow: `0 24px 60px ${accent.fade(0.188)}`,
                      border: `2px solid ${accent.fade(0.133)}`,
                      flexDirection: "column",
                    }}
                  >
                    {/* Back header stripe */}
                    <div
                      style={{
                        background: `linear-gradient(90deg,${accent.from},${accent.to})`,
                        padding: "14px 24px",
                        display: "flex",
                        alignItems: "center",
                        gap: 10,
                        flexShrink: 0,
                      }}
                    >
                      <span style={{ fontSize: 14 }}>📖</span>
                      <span
                        style={{
                          color: "var(--on-brand)",
                          fontSize: 11,
                          fontWeight: 800,
                          letterSpacing: "0.08em",
                          textTransform: "uppercase",
                        }}
                      >
                        {currentItem?.title}
                      </span>
                    </div>

                    {/* Content area */}
                    <div
                      style={{
                        flex: 1,
                        overflowY: "auto",
                        padding: "1.5rem 2rem",
                      }}
                    >
                      {currentItem?.type === "TOPIC" ? (
                        <p style={{ color: "var(--text-primary)", fontSize: 15, lineHeight: 1.75, whiteSpace: "pre-wrap" }}>
                          {currentItem.content || "Explain this topic in your own words. Could you answer an exam question on it?"}
                        </p>
                      ) : currentItem?.content && currentItem.content.trim() ? (
                        <div
                          className="lr-content"
                          style={{
                            color: "var(--text-primary)",
                            fontSize: 15,
                            lineHeight: 1.75,
                            fontFamily: "'Inter',sans-serif",
                          }}
                          dangerouslySetInnerHTML={{
                            __html: currentItem.content,
                          }}
                        />
                      ) : (
                        <div
                          style={{
                            display: "flex",
                            flexDirection: "column",
                            alignItems: "center",
                            justifyContent: "center",
                            height: "100%",
                            gap: 12,
                            opacity: 0.5,
                          }}
                        >
                          <span style={{ fontSize: 36 }}>📝</span>
                          <p
                            style={{
                              color: "var(--chart-label)",
                              fontSize: 14,
                              fontStyle: "italic",
                              textAlign: "center",
                            }}
                          >
                            No notes written for this card yet.
                          </p>
                        </div>
                      )}
                    </div>
                  </div>
                </div>
              </div>

              {/* ── Action buttons ────────────────────────────────── */}
              <div
                style={{
                  display: "flex",
                  gap: 14,
                  width: "100%",
                  maxWidth: 680,
                  transition: "opacity 0.3s, transform 0.3s",
                  opacity: isFlipped ? 1 : 0,
                  transform: isFlipped ? "translateY(0)" : "translateY(10px)",
                  pointerEvents: isFlipped ? "auto" : "none",
                }}
              >
                {/* Review Later */}
                <button
                  onClick={handleReviewLater}
                  style={{
                    flex: 1,
                    padding: "16px 0",
                    background: "var(--bg-surface)",
                    backdropFilter: "blur(12px)",
                    border: "2px solid var(--border-subtle)",
                    borderRadius: 18,
                    color: "var(--primary-accent-text)",
                    fontWeight: 700,
                    fontSize: 14,
                    cursor: "pointer",
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    gap: 8,
                    transition: "all 0.2s ease",
                    boxShadow: "0 4px 16px rgba(0,0,0,0.05)",
                  }}
                  onMouseEnter={e => {
                    e.currentTarget.style.background = "rgb(var(--brand-570)/0.06)";
                    e.currentTarget.style.borderColor = "rgb(var(--brand-570)/0.3)";
                    e.currentTarget.style.transform = "translateY(-2px)";
                  }}
                  onMouseLeave={e => {
                    e.currentTarget.style.background = "var(--bg-surface)";
                    e.currentTarget.style.borderColor = "rgb(var(--brand-570)/0.15)";
                    e.currentTarget.style.transform = "translateY(0)";
                  }}
                >
                  <span style={{ fontSize: 16 }}>↩</span> Review Later
                </button>

                {/* Forgot */}
                <button
                  onClick={() => handleAnswer(false)}
                  disabled={saving}
                  style={{
                    flex: 1,
                    padding: "16px 0",
                    background: "var(--bg-surface)",
                    border: "2px solid rgba(186,26,26,0.35)",
                    borderRadius: 18,
                    color: "#ba1a1a",
                    fontWeight: 700,
                    fontSize: 14,
                    cursor: saving ? "not-allowed" : "pointer",
                    opacity: saving ? 0.7 : 1,
                  }}
                >
                  Forgot
                </button>

                {/* Got It */}
                <button
                  onClick={() => handleAnswer(true)}
                  disabled={saving}
                  style={{
                    flex: 1,
                    padding: "16px 0",
                    background: `linear-gradient(135deg,${accent.from},${accent.to})`,
                    border: "none",
                    borderRadius: 18,
                    color: "var(--on-brand)",
                    fontWeight: 700,
                    fontSize: 14,
                    cursor: saving ? "not-allowed" : "pointer",
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    gap: 8,
                    transition: "all 0.2s ease",
                    boxShadow: `0 8px 24px ${accent.fade(0.267)}`,
                    opacity: saving ? 0.7 : 1,
                  }}
                  onMouseEnter={e => {
                    if (!saving) {
                      e.currentTarget.style.transform = "translateY(-2px)";
                      e.currentTarget.style.boxShadow = `0 12px 32px ${accent.fade(0.333)}`;
                    }
                  }}
                  onMouseLeave={e => {
                    e.currentTarget.style.transform = "translateY(0)";
                    e.currentTarget.style.boxShadow = `0 8px 24px ${accent.fade(0.267)}`;
                  }}
                >
                  {saving ? (
                    <>⏳ Saving…</>
                  ) : (
                    <><span style={{ fontSize: 16 }}>✓</span> Got It!</>
                  )}
                </button>
              </div>

              {/* ── Flip hint (only pre-flip) ─────────────────────── */}
              {!isFlipped && (
                <p
                  style={{
                    textAlign: "center",
                    color: "var(--chart-label)",
                    fontSize: 12,
                    fontWeight: 600,
                    letterSpacing: "0.04em",
                    animation: "lr-float 2.5s ease-in-out infinite",
                  }}
                >
                  Click the card to reveal the other side
                </p>
              )}
            </div>
          )}
        </main>
      </div>
    </div>
  );
}
