import api from "./api";

export const getReviewQueue = () => api.get("/reviews");

export const recordReview = ({ type, id }, remembered) =>
  api.post(`/reviews/${type}/${id}`, { remembered });
