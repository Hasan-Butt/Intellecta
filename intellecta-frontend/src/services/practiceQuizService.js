import api from "./api";
import { AI_TIMEOUT_MS } from "./aiService";

export const getPracticeQuizzes = () => api.get("/practice-quizzes");

export const getPracticeQuiz = (id) => api.get(`/practice-quizzes/${id}`);

export const draftPracticeQuiz = (noteId, questionCount) =>
  api.post("/practice-quizzes/draft", { noteId, questionCount }, { timeout: AI_TIMEOUT_MS });

export const savePracticeQuiz = (quiz) => api.post("/practice-quizzes", quiz);

export const deletePracticeQuiz = (id) => api.delete(`/practice-quizzes/${id}`);
