import { useEffect, useState } from "react";
import { GraduationCap, Loader2, RefreshCw } from "lucide-react";
import Swal from "sweetalert2";
import {
  disconnectClassroom,
  getClassroomStatus,
  startClassroomConnect,
  syncClassroom,
} from "../../services/classroomService";

const count = (n, noun) => `${n} ${noun}${n === 1 ? "" : "s"}`;

function describeSync({ coursesAdded, deadlinesAdded, deadlinesUpdated, coursesWithoutAccess }) {
  const parts = [];
  if (coursesAdded) parts.push(`${count(coursesAdded, "course")} added`);
  if (deadlinesAdded) parts.push(`${count(deadlinesAdded, "deadline")} added`);
  if (deadlinesUpdated) parts.push(`${count(deadlinesUpdated, "deadline")} moved`);
  const summary = parts.length ? `${parts.join(", ")}.` : "Everything is already up to date.";
  return coursesWithoutAccess
    ? `${summary} Google did not share the coursework of ${count(coursesWithoutAccess, "course")}.`
    : summary;
}

export default function ClassroomCard({ redirect = (url) => window.location.assign(url) }) {
  const [connection, setConnection] = useState(null);
  const [busy, setBusy] = useState(null); // "connect" | "sync" | "disconnect"
  const [message, setMessage] = useState(null);
  const [error, setError] = useState(null);

  const loadStatus = async () => {
    try {
      const res = await getClassroomStatus();
      setConnection(res.data);
    } catch (err) {
      setError("Could not check your Google Classroom connection.");
    }
  };

  useEffect(() => {
    loadStatus();
  }, []);

  const run = async (action, work) => {
    setBusy(action);
    setMessage(null);
    setError(null);
    try {
      await work();
    } catch (err) {
      setError(err.response?.data?.message || "Something went wrong. Please try again.");
      await loadStatus(); // Google may have ended the connection.
    } finally {
      setBusy(null);
    }
  };

  const connect = () =>
    run("connect", async () => {
      const res = await startClassroomConnect();
      redirect(res.data.url);
    });

  const sync = () =>
    run("sync", async () => {
      const res = await syncClassroom();
      setMessage(describeSync(res.data));
      setConnection((prev) => ({ ...prev, lastSyncedAt: res.data.syncedAt }));
    });

  const disconnect = async () => {
    const answer = await Swal.fire({
      icon: "question",
      title: "Disconnect Google Classroom?",
      text: "Courses and deadlines you already imported stay in Intellecta.",
      showCancelButton: true,
      confirmButtonText: "Disconnect",
      confirmButtonColor: "var(--primary-accent)",
    });
    if (!answer.isConfirmed) return;
    await run("disconnect", async () => {
      await disconnectClassroom();
      setConnection((prev) => ({ ...prev, status: "NOT_CONNECTED", lastSyncedAt: null }));
      setMessage("Google Classroom is disconnected.");
    });
  };

  const status = connection?.status;
  const buttonClass =
    "py-3 px-6 justify-center text-xs font-black uppercase tracking-widest disabled:opacity-50 flex items-center gap-2";

  return (
    <section className="p-6 rounded-2xl bg-[var(--bg-pill)] border border-[var(--border-subtle)] space-y-5">
      <div className="flex items-start gap-4">
        <GraduationCap className="text-[var(--primary-accent)] mt-1 shrink-0" size={24} />
        <div>
          <h3 className="text-sm font-black text-[var(--text-primary)] uppercase tracking-widest">Google Classroom</h3>
          <p className="text-xs text-[var(--text-secondary)] font-medium mt-1">
            Import your classes and due dates into your schedule, coverage tracker and exam countdowns.
            Intellecta can only read them and never changes anything in Classroom.
          </p>
        </div>
      </div>

      {!connection && !error && (
        <p className="text-xs font-bold text-[var(--text-muted)]">Checking connection...</p>
      )}

      {connection && !connection.configured && (
        <p className="text-xs font-bold text-[var(--text-muted)]">Google Classroom is not available on this server yet.</p>
      )}

      {connection?.configured && status === "NEEDS_RECONNECT" && (
        <p role="alert" className="text-xs font-bold text-amber-600 dark:text-amber-400">
          Google Classroom access has expired or was removed. Reconnect to keep importing.
        </p>
      )}

      {status === "CONNECTED" && (
        <p className="text-xs font-bold text-[var(--text-secondary)]">
          Connected.{" "}
          {connection.lastSyncedAt
            ? `Last synced ${new Date(connection.lastSyncedAt).toLocaleString()}.`
            : "Not synced yet."}
        </p>
      )}

      {message && <p role="status" className="text-xs font-bold text-emerald-600 dark:text-emerald-400">{message}</p>}
      {error && <p role="alert" className="text-xs font-bold text-red-500">{error}</p>}

      <div className="flex flex-wrap gap-3">
        {connection?.configured && status !== "CONNECTED" && (
          <button type="button" onClick={connect} disabled={!!busy} className={`btn-primary ${buttonClass}`}>
            {busy === "connect" && <Loader2 size={16} className="animate-spin" />}
            {status === "NEEDS_RECONNECT" ? "Reconnect" : "Connect"}
          </button>
        )}
        {connection?.configured && status === "CONNECTED" && (
          <button type="button" onClick={sync} disabled={!!busy} className={`btn-primary ${buttonClass}`}>
            <RefreshCw size={16} className={busy === "sync" ? "animate-spin" : ""} />
            {busy === "sync" ? "Syncing..." : "Sync now"}
          </button>
        )}
        {status && status !== "NOT_CONNECTED" && (
          <button type="button" onClick={disconnect} disabled={!!busy} className={`neu-btn text-[var(--text-secondary)] ${buttonClass}`}>
            {busy === "disconnect" ? "Disconnecting..." : "Disconnect"}
          </button>
        )}
      </div>
    </section>
  );
}
