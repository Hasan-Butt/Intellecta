import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import LightReview from "./LightReview";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const optics = { id: 1, title: "Optics", content: "<p>Snell's law</p>" };
const waves = { id: 2, title: "Waves", content: "" };

// A title is printed on both the front and the back of its card.
const findCard = (title) => screen.findByRole("heading", { name: title });

// The answer buttons only accept clicks once the card has been flipped.
const flipCard = async (title) => userEvent.click(await findCard(title));

beforeEach(() => logInAs("STUDENT"));

test("shows the first flagged note as a card, with its content on the back", async () => {
  mockApi(api, { "GET /notes/user/7/review-queue": [optics, waves] });
  renderPage(<LightReview />);

  userEvent.click(await findCard("Optics"));

  expect(screen.getByText("Snell's law")).toBeInTheDocument();
  expect(screen.getByText("1 / 2")).toBeInTheDocument();
  expect(screen.getByText("1 remaining")).toBeInTheDocument();
  // The hint is only there until the card is flipped.
  expect(screen.queryByText("Click the card to reveal your notes")).not.toBeInTheDocument();
});

test("says so when a card has no notes", async () => {
  mockApi(api, { "GET /notes/user/7/review-queue": [waves] });
  renderPage(<LightReview />);

  await findCard("Waves");

  expect(screen.getByText("No notes written for this card yet.")).toBeInTheDocument();
});

test("Got It unflags the note and moves to the next card, then finishes", async () => {
  mockApi(api, {
    "GET /notes/user/7/review-queue": [optics, waves],
    "PATCH /notes/user/7/1/review": {},
    "PATCH /notes/user/7/2/review": {},
  });
  renderPage(<LightReview />);
  await flipCard("Optics");

  userEvent.click(screen.getByRole("button", { name: /Got It!/ }));
  await flipCard("Waves");
  expect(api.patch).toHaveBeenCalledWith("/notes/user/7/1/review");
  expect(screen.getByText("1 / 1")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: /Got It!/ }));
  expect(await screen.findByRole("heading", { name: "All caught up!" })).toBeInTheDocument();
  expect(api.patch).toHaveBeenLastCalledWith("/notes/user/7/2/review");
});

test("Review Later moves on without unflagging the note", async () => {
  mockApi(api, { "GET /notes/user/7/review-queue": [optics, waves] });
  renderPage(<LightReview />);
  await flipCard("Optics");

  userEvent.click(screen.getByRole("button", { name: /Review Later/ }));

  await findCard("Waves");
  expect(screen.getByText("2 / 2")).toBeInTheDocument();
  expect(api.patch).not.toHaveBeenCalled();
});

test("an empty queue is caught up and leads back to the dashboard", async () => {
  mockApi(api, { "GET /notes/user/7/review-queue": [] });
  renderPage(
    <Routes>
      <Route path="/light-review" element={<LightReview />} />
      <Route path="/studentDashboard" element={<p>dashboard page</p>} />
    </Routes>,
    { route: "/light-review" }
  );

  expect(await screen.findByRole("heading", { name: "All caught up!" })).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Return to Dashboard" }));
  expect(screen.getByText("dashboard page")).toBeInTheDocument();
});

test("stops loading when the queue cannot be fetched", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /notes/user/7/review-queue": new Error("offline") });
  renderPage(<LightReview />);

  await waitFor(() => expect(screen.queryByText("Loading flashcards…")).not.toBeInTheDocument());
  expect(screen.getByRole("heading", { name: "Light Review" })).toBeInTheDocument();
  expect(console.error).toHaveBeenCalledWith("Failed to load review queue:", expect.any(Error));
});
