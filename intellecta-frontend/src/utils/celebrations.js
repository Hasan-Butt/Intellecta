const PROGRESS_EVENT = "intellecta_progress";

/**
 * Call after something that can earn XP, a streak day or a badge. The server decides what there is
 * to celebrate. With { onNextPage: true } nothing plays until the user moves to another page.
 */
export const announceProgress = ({ onNextPage = false } = {}) =>
  window.dispatchEvent(new CustomEvent(PROGRESS_EVENT, { detail: { onNextPage } }));

export const onProgress = (listener) => {
  const handle = (event) => listener(event.detail);
  window.addEventListener(PROGRESS_EVENT, handle);
  return () => window.removeEventListener(PROGRESS_EVENT, handle);
};

const CHANGED_EVENT = "userDataUpdated";
const CHANGED_KEY = "intellecta_progress_changed";

/** Call when XP, level or streak changed. Everything that shows them loads them again, in every open tab. */
export const progressChanged = () => {
  window.dispatchEvent(new Event(CHANGED_EVENT));
  try {
    localStorage.setItem(CHANGED_KEY, String(Date.now())); // the other tabs get a storage event
  } catch (e) {}
};

export const onProgressChanged = (listener) => {
  const handleStorage = (event) => event.key === CHANGED_KEY && listener();
  window.addEventListener(CHANGED_EVENT, listener);
  window.addEventListener("storage", handleStorage);
  return () => {
    window.removeEventListener(CHANGED_EVENT, listener);
    window.removeEventListener("storage", handleStorage);
  };
};
