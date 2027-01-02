import { useEffect, useState } from "react";
import { Bell, Loader2 } from "lucide-react";
import {
  findReminderDevice,
  getReminderStatus,
  removeReminderDevice,
  saveReminderDevice,
} from "../../services/reminderService";
import { getPushSubscription, isPushSupported, subscribeToPush, unsubscribeFromPush } from "../../utils/pwa";

const DEFAULTS = { studyBlocks: true, reviews: true, exams: true, remindAt: "17:00" };

const TOPICS = [
  ["studyBlocks", "Study blocks planned for the day"],
  ["reviews", "Reviews that are due"],
  ["exams", "Exams in 7, 3 and 1 days, and on the day"],
];

const buttonClass = "px-6 py-3 rounded-2xl text-sm font-black flex items-center gap-2 disabled:opacity-60";

export default function RemindersCard() {
  const [publicKey, setPublicKey] = useState(undefined); // undefined while loading, null when not set up
  const [subscription, setSubscription] = useState(null); // set while reminders are on
  const [settings, setSettings] = useState(DEFAULTS);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState(null);
  const [error, setError] = useState(null);
  const supported = isPushSupported();

  useEffect(() => {
    if (!supported) return;
    const load = async () => {
      const status = await getReminderStatus();
      const current = await getPushSubscription();
      const saved = current && (await findReminderDevice(current.endpoint)).data;
      if (saved) {
        setSettings({ ...saved, remindAt: saved.remindAt.slice(0, 5) });
        setSubscription(current);
      }
      setPublicKey(status.data.publicKey);
    };
    load().catch((e) => {
      console.error(e);
      setError("Could not check your reminders. Please reload the page.");
    });
  }, [supported]);

  const run = async (action, done) => {
    setBusy(true);
    setMessage(null);
    setError(null);
    try {
      await action();
      setMessage(done);
    } catch (e) {
      console.error(e);
      setError(e.response?.data?.message || (e.response ? "Something went wrong. Please try again." : e.message));
    } finally {
      setBusy(false);
    }
  };

  const turnOn = () =>
    run(async () => {
      const created = await subscribeToPush(publicKey);
      try {
        await saveReminderDevice(created, settings);
      } catch (e) {
        await unsubscribeFromPush();
        throw e;
      }
      setSubscription(created);
    }, "Reminders are on for this device.");

  const save = () => run(() => saveReminderDevice(subscription, settings), "Saved.");

  const turnOff = () =>
    run(async () => {
      await removeReminderDevice(subscription.endpoint);
      await unsubscribeFromPush();
      setSubscription(null);
    }, "Reminders are off for this device.");

  const nothingChosen = TOPICS.every(([key]) => !settings[key]);

  return (
    <section className="neu p-6 rounded-3xl flex flex-col gap-5">
      <div className="flex items-start gap-4">
        <div className="p-3 rounded-2xl neu-inset text-[var(--primary-accent)]"><Bell size={22} /></div>
        <div>
          <h3 className="text-sm font-black text-[var(--text-primary)] uppercase tracking-widest">Daily reminder</h3>
          <p className="text-xs text-[var(--text-secondary)] font-medium mt-1">
            One notification a day with what you choose below, even when Intellecta is closed. It applies to this device
            only, and logging out turns it off.
          </p>
        </div>
      </div>

      {!supported && (
        <p className="text-xs font-bold text-[var(--text-muted)]">
          This browser cannot show reminders. On an iPhone or iPad, add Intellecta to your home screen and open it from
          there.
        </p>
      )}
      {supported && publicKey === undefined && !error && (
        <p className="text-xs font-bold text-[var(--text-muted)]">Checking reminders...</p>
      )}
      {publicKey === null && (
        <p className="text-xs font-bold text-[var(--text-muted)]">Reminders are not available on this server yet.</p>
      )}

      {publicKey && (
        <>
          <fieldset className="flex flex-col gap-3">
            <legend className="sr-only">Remind me about</legend>
            {TOPICS.map(([key, label]) => (
              <label key={key} className="flex items-center gap-3 text-sm font-semibold text-[var(--text-primary)]">
                <input
                  type="checkbox"
                  checked={settings[key]}
                  onChange={(e) => setSettings({ ...settings, [key]: e.target.checked })}
                />
                {label}
              </label>
            ))}
          </fieldset>
          <label className="flex items-center gap-3 text-sm font-semibold text-[var(--text-primary)]">
            Remind me at
            <input
              type="time"
              value={settings.remindAt}
              onChange={(e) => setSettings({ ...settings, remindAt: e.target.value })}
              className="rounded-xl px-3 py-2 border bg-transparent border-[var(--border-default)]"
            />
          </label>
          <div className="flex flex-wrap gap-3">
            <button
              type="button"
              onClick={subscription ? save : turnOn}
              disabled={busy || nothingChosen || !settings.remindAt}
              className={`btn-primary ${buttonClass}`}
            >
              {busy && <Loader2 size={16} className="animate-spin" />}
              {subscription ? "Save changes" : "Turn on reminders"}
            </button>
            {subscription && (
              <button type="button" onClick={turnOff} disabled={busy} className={`neu-btn text-[var(--text-secondary)] ${buttonClass}`}>
                Turn off
              </button>
            )}
          </div>
        </>
      )}

      {message && <p role="status" className="text-xs font-bold text-emerald-600 dark:text-emerald-400">{message}</p>}
      {error && <p role="alert" className="text-xs font-bold text-red-500">{error}</p>}
    </section>
  );
}
