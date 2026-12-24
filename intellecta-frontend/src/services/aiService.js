import api from "./api";

// The backend waits up to two minutes for an AI answer.
export const AI_TIMEOUT_MS = 130000;

/** Resolves to { available, remainingToday }. */
export const getAiStatus = () => api.get("/ai/status");
