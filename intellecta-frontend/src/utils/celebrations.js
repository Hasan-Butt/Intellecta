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
