// Installing the app and receiving push messages on this device.

export function registerServiceWorker() {
  if (!("serviceWorker" in navigator)) return;
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/service-worker.js").catch((e) => console.error("Service worker failed:", e));
  });
}

// ── Installing ───────────────────────────────────────────────────────────────

let installPrompt = null;
const installListeners = new Set();

function setInstallPrompt(prompt) {
  installPrompt = prompt;
  installListeners.forEach((listener) => listener());
}

/** The browser offers the prompt once, soon after the page loads, so this has to run at startup. */
export function rememberInstallPrompt() {
  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    setInstallPrompt(event);
  });
  window.addEventListener("appinstalled", () => setInstallPrompt(null));
}

// Shaped for React's useSyncExternalStore.
export const canInstall = () => installPrompt !== null;
export function onInstallChange(listener) {
  installListeners.add(listener);
  return () => installListeners.delete(listener);
}

export async function installApp() {
  const prompt = installPrompt;
  setInstallPrompt(null); // a prompt can be used only once
  await prompt.prompt();
}

// ── Push ─────────────────────────────────────────────────────────────────────

export const isPushSupported = () =>
  "serviceWorker" in navigator && "PushManager" in window && "Notification" in window;

function toBytes(base64Url) {
  const base64 = base64Url.replace(/-/g, "+").replace(/_/g, "/");
  return Uint8Array.from(atob(base64), (char) => char.charCodeAt(0));
}

/** This device's push subscription, or null. */
export async function getPushSubscription() {
  if (!isPushSupported()) return null;
  const registration = await navigator.serviceWorker.getRegistration();
  return registration ? registration.pushManager.getSubscription() : null;
}

/** Must be called from a click, or browsers refuse to ask for permission. */
export async function subscribeToPush(publicKey) {
  if ((await Notification.requestPermission()) !== "granted") {
    throw new Error("Notifications are blocked. Allow them for this site in your browser's settings, then try again.");
  }
  // An old subscription may belong to an earlier server key, which the browser would refuse to replace.
  await unsubscribeFromPush();
  const registration = await navigator.serviceWorker.ready;
  return registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: toBytes(publicKey) });
}

export async function unsubscribeFromPush() {
  const subscription = await getPushSubscription();
  if (subscription) await subscription.unsubscribe();
}
