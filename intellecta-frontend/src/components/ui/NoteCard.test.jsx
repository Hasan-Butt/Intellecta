import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import NoteCard from "./NoteCard";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const note = {
  id: 12, title: "Entropy", category: "ADVANCED_PHYSICS", content: "<b>Disorder</b> grows", tags: ["thermo", "exam"],
  source: "Lecture 4", isPinned: false,
};

let handlers;

function renderCard(props) {
  return renderPage(<NoteCard note={note} {...handlers} {...props} />);
}

beforeEach(() => {
  logInAs();
  handlers = { onRefresh: jest.fn(), onSelect: jest.fn(), onEdit: jest.fn() };
});

test("shows the note with its tags, source and formatted content", () => {
  mockApi(api);
  renderCard();

  expect(screen.getByRole("heading", { name: "Entropy" })).toBeInTheDocument();
  expect(screen.getByText("#thermo")).toBeInTheDocument();
  expect(screen.getByText("From: Lecture 4")).toBeInTheDocument();
  expect(screen.getByText("Disorder", { selector: "b" })).toBeInTheDocument();
  expect(screen.queryByText("PINNED")).not.toBeInTheDocument();
});

test("marks a pinned note and names a missing source", () => {
  mockApi(api);
  renderCard({ note: { ...note, isPinned: true, source: null, tags: null } });

  expect(screen.getByText("PINNED")).toBeInTheDocument();
  expect(screen.getByText("From: Personal Note")).toBeInTheDocument();
});

test("a click selects, a double click edits", () => {
  mockApi(api);
  renderCard();

  userEvent.click(screen.getByRole("heading", { name: "Entropy" }));
  expect(handlers.onSelect).toHaveBeenCalledWith(12);
  expect(handlers.onEdit).not.toHaveBeenCalled();

  userEvent.dblClick(screen.getByRole("heading", { name: "Entropy" }));
  expect(handlers.onEdit).toHaveBeenCalledWith(note);
});

test("the bookmark toggles the pin without selecting the note", async () => {
  mockApi(api, { "PATCH /notes/user/7/12/pin": {} });
  const { container } = renderCard();

  // The bookmark is a bare icon with no role or label.
  // eslint-disable-next-line testing-library/no-container, testing-library/no-node-access
  userEvent.click(container.querySelector(".lucide-bookmark"));

  await waitFor(() => expect(handlers.onRefresh).toHaveBeenCalledTimes(1));
  expect(api.patch).toHaveBeenCalledWith("/notes/user/7/12/pin");
  expect(handlers.onSelect).not.toHaveBeenCalled();
});

test("deleting asks first, then removes the note and refreshes", async () => {
  mockApi(api, { "DELETE /notes/user/7/12": {} });
  renderCard();

  userEvent.click(screen.getByRole("button", { name: "" }));
  expect(screen.getByRole("heading", { name: 'Delete "Entropy"?' })).toBeInTheDocument();
  expect(api.delete).not.toHaveBeenCalled();
  expect(handlers.onSelect).not.toHaveBeenCalled();

  userEvent.click(screen.getByRole("button", { name: "Delete" }));

  await waitFor(() => expect(handlers.onRefresh).toHaveBeenCalledTimes(1));
  expect(api.delete).toHaveBeenCalledWith("/notes/user/7/12");
  expect(screen.queryByRole("heading", { name: 'Delete "Entropy"?' })).not.toBeInTheDocument();
});

test("a failed delete does not refresh the list", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "DELETE /notes/user/7/12": new Error("offline") });
  renderCard();

  userEvent.click(screen.getByRole("button", { name: "" }));
  userEvent.click(screen.getByRole("button", { name: "Delete" }));

  await waitFor(() => expect(logged).toHaveBeenCalledWith("Failed to delete note:", expect.any(Error)));
  expect(handlers.onRefresh).not.toHaveBeenCalled();
});
