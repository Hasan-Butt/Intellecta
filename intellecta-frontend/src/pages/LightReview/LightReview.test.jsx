import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import LightReview from "./LightReview";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

// The same id on purpose: ids are only unique within a type.
const optics = { type: "NOTE", id: 1, title: "Optics", subtitle: "Note · Due today", content: "<p>Snell's law</p>" };
const waves = { type: "TOPIC", id: 1, title: "Waves", subtitle: "Physics · 2 days overdue", content: "a < b" };

// A title is printed on both the front and the back of its card.
const findCard = (title) => screen.findByRole("heading", { name: title });

// The answer buttons only accept clicks once the card has been flipped.
const flipCard = async (title) => userEvent.click(await findCard(title));

const queue = (due, nextDueOn = null) => ({ due, nextDueOn });

beforeEach(() => logInAs("STUDENT"));

test("shows the first due item as a card, with its content on the back", async () => {
  mockApi(api, { "GET /reviews": queue([optics, waves]) });
  renderPage(<LightReview />);

  userEvent.click(await findCard("Optics"));

  expect(screen.getByText("Snell's law")).toBeInTheDocument();
  expect(screen.getByText("Note · Due today")).toBeInTheDocument();
  expect(screen.getByText("1 / 2")).toBeInTheDocument();
  expect(screen.getByText("1 remaining")).toBeInTheDocument();
  expect(screen.queryByText("Click the card to reveal the other side")).not.toBeInTheDocument();
});

test("shows a topic's description as text, or asks to recall it when there is none", async () => {
  mockApi(api, { "GET /reviews": queue([waves, { ...waves, id: 2, title: "Heat", content: null }]) });
  renderPage(<LightReview />);

  await flipCard("Waves");
  expect(screen.getByText("a < b")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: /Review Later/ }));

  await findCard("Heat");
  expect(screen.getByText(/Explain this topic in your own words/)).toBeInTheDocument();
});

test("says so when a note has no content", async () => {
  mockApi(api, { "GET /reviews": queue([{ ...optics, content: "" }]) });
  renderPage(<LightReview />);

  await findCard("Optics");

  expect(screen.getByText("No notes written for this card yet.")).toBeInTheDocument();
});

test("saves each answer, then says when the next review is", async () => {
  mockApi(api, {
    "GET /reviews": queue([optics, waves], "2099-05-20"),
    "POST /reviews/NOTE/1": { nextDueOn: "2099-05-04" },
    "POST /reviews/TOPIC/1": { nextDueOn: "2099-05-02" },
  });
  renderPage(<LightReview />);
  await flipCard("Optics");

  userEvent.click(screen.getByRole("button", { name: /Got It!/ }));
  await flipCard("Waves");
  expect(api.post).toHaveBeenLastCalledWith("/reviews/NOTE/1", { remembered: true });
  expect(screen.getByText("1 / 1")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Forgot" }));
  expect(await screen.findByRole("heading", { name: "All caught up!" })).toBeInTheDocument();
  expect(api.post).toHaveBeenLastCalledWith("/reviews/TOPIC/1", { remembered: false });
  expect(screen.getByText(`Your next review is on ${new Date(2099, 4, 2).toLocaleDateString()}.`)).toBeInTheDocument();
});

test("keeps the card when an answer could not be saved", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /reviews": queue([optics]), "POST /reviews/NOTE/1": httpError(500) });
  renderPage(<LightReview />);
  await flipCard("Optics");

  userEvent.click(screen.getByRole("button", { name: /Got It!/ }));

  expect(await screen.findByRole("alert")).toHaveTextContent("Your answer was not saved");
  expect(await findCard("Optics")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: /Got It!/ })).toBeEnabled();
});

test("Review Later moves on without answering", async () => {
  mockApi(api, { "GET /reviews": queue([optics, waves]) });
  renderPage(<LightReview />);
  await flipCard("Optics");
  userEvent.click(screen.getByRole("button", { name: /Review Later/ }));

  await flipCard("Waves");
  expect(screen.getByText("2 / 2")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: /Review Later/ }));

  expect(await screen.findByRole("heading", { name: "Done for now" })).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();
});

test("an empty queue is caught up and leads back to the dashboard", async () => {
  mockApi(api, { "GET /reviews": queue([]) });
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

test("does not claim to be caught up when the queue cannot be fetched", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /reviews": new Error("offline") });
  renderPage(<LightReview />);

  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load your review queue");
  await waitFor(() => expect(screen.queryByText("Loading flashcards…")).not.toBeInTheDocument());
  expect(screen.queryByRole("heading", { name: "All caught up!" })).not.toBeInTheDocument();
});
