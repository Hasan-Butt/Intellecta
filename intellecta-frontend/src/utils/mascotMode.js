import api from "../services/api";
import { getUserId } from "./auth";

const EVENT = "intellecta_mascot";

/** Shows the change everywhere at once, then saves it for the user. mode is "on", "mini" or "off". */
export async function saveMascotMode(mode) {
  window.dispatchEvent(new CustomEvent(EVENT, { detail: mode }));
  await api.put(`/users/${getUserId()}/profile`, { mascot: mode });
}

export function onMascotMode(listener) {
  const handle = (event) => listener(event.detail);
  window.addEventListener(EVENT, handle);
  return () => window.removeEventListener(EVENT, handle);
}
