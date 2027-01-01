import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { Loader2 } from "lucide-react";
import { finishClassroomConnect, syncClassroom } from "../../services/classroomService";

const SETTINGS_URL = "/settings?tab=integrations";

/** Google sends the browser here after the consent screen. */
export default function ClassroomCallback() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [step, setStep] = useState("Connecting to Google Classroom...");
  const [error, setError] = useState(null);
  const started = useRef(false);

  useEffect(() => {
    // The code works only once, and StrictMode runs effects twice in development.
    if (started.current) return;
    started.current = true;

    const finish = async () => {
      const code = params.get("code");
      const state = params.get("state");
      if (!code || !state) {
        setError(
          params.get("error") === "access_denied"
            ? "You did not give Intellecta access, so nothing was connected."
            : "Google did not complete the connection. Please try again."
        );
        return;
      }
      try {
        await finishClassroomConnect(code, state);
      } catch (err) {
        setError(err.response?.data?.message || "Could not connect Google Classroom. Please try again.");
        return;
      }
      setStep("Importing your classes and due dates...");
      try {
        await syncClassroom();
      } catch (err) {
        setError("Google Classroom is connected, but the first import failed. Use Sync now in Settings to try again.");
        return;
      }
      navigate(SETTINGS_URL, { replace: true });
    };
    finish();
  }, [params, navigate]);

  return (
    <main className="min-h-screen flex flex-col items-center justify-center gap-4 p-6 text-center bg-[var(--bg-page)]">
      {error ? (
        <>
          <p role="alert" className="font-bold text-[var(--text-primary)] max-w-md">{error}</p>
          <Link to={SETTINGS_URL} replace className="btn-primary px-6 py-3 text-sm font-bold">Back to Settings</Link>
        </>
      ) : (
        <>
          <Loader2 className="animate-spin text-[var(--primary-accent)]" size={40} />
          <p role="status" className="font-bold text-[var(--text-secondary)]">{step}</p>
        </>
      )}
    </main>
  );
}
