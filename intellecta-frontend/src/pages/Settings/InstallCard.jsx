import { useSyncExternalStore } from "react";
import { Download } from "lucide-react";
import { canInstall, installApp, onInstallChange } from "../../utils/pwa";

/** Shown only while the browser offers to install the app. */
export default function InstallCard() {
  const available = useSyncExternalStore(onInstallChange, canInstall);
  if (!available) return null;
  return (
    <section className="neu p-6 rounded-3xl flex flex-wrap items-center justify-between gap-4">
      <div>
        <h3 className="text-sm font-black text-[var(--text-primary)] uppercase tracking-widest">Install Intellecta</h3>
        <p className="text-xs text-[var(--text-secondary)] font-medium mt-1">
          Open it from your home screen or desktop, in its own window.
        </p>
      </div>
      <button
        type="button"
        onClick={installApp}
        className="btn-primary px-6 py-3 rounded-2xl text-sm font-black flex items-center gap-2"
      >
        <Download size={16} /> Install
      </button>
    </section>
  );
}
