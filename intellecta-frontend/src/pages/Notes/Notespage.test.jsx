/* eslint-disable testing-library/no-node-access -- the page has controls with no label or role */
import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import NotesPage from "./Notespage";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const note = (id, title, extra = {}) => ({
  id, title, content: `<p>About ${title}</p>`, category: "LITERATURE", source: "Personal Note",
  tags: [], isPinned: false, isSpecial: false, flaggedForReview: false, ...extra,
});

const optics = note(1, "Optics", { tags: ["exam"], isPinned: true, category: "ADVANCED_PHYSICS" });
const hamlet = note(2, "Hamlet", { tags: ["exam", "essay"], flaggedForReview: true });
const inflation = note(3, "Inflation");

const titles = () => screen.queryAllByRole("heading", { level: 3 }).map((h) => h.textContent);
const card = (title) => screen.getByRole("heading", { name: title }).closest(".group");

beforeEach(() => logInAs("STUDENT"));

test("lists the notes with their content", async () => {
  mockApi(api, { "GET /notes/user/7": [optics, hamlet, inflation] });
  renderPage(<NotesPage />);

  expect(await screen.findByText("About Optics")).toBeInTheDocument();
  expect(titles()).toEqual(["Optics", "Hamlet", "Inflation"]);
  expect(within(card("Optics")).getByText("PINNED")).toBeInTheDocument();
});

test("search, tabs and tag filters narrow the list", async () => {
  mockApi(api, { "GET /notes/user/7": [optics, hamlet, inflation] });
  renderPage(<NotesPage />);
  await screen.findByText("About Optics");

  userEvent.type(screen.getByPlaceholderText("Search..."), "infl");
  expect(titles()).toEqual(["Inflation"]);
  userEvent.clear(screen.getByPlaceholderText("Search..."));

  userEvent.click(screen.getByRole("button", { name: "pinned Notes" }));
  expect(titles()).toEqual(["Optics"]);
  userEvent.click(screen.getByRole("button", { name: "review Notes" }));
  expect(titles()).toEqual(["Hamlet"]);
  userEvent.click(screen.getByRole("button", { name: "all Notes" }));

  userEvent.click(screen.getByRole("button", { name: "#exam" }));
  expect(titles()).toEqual(["Optics", "Hamlet"]);
  userEvent.click(screen.getByRole("button", { name: "#essay" }));
  expect(titles()).toEqual(["Hamlet"]);
});

test("adding a tag to selected notes keeps their other fields and tags", async () => {
  mockApi(api, {
    "GET /notes/user/7": [optics, hamlet, inflation],
    "PUT /notes/user/7/1": {},
    "PUT /notes/user/7/3": {},
  });
  renderPage(<NotesPage />);
  await screen.findByText("About Optics");

  userEvent.click(card("Optics"));
  userEvent.click(card("Inflation"));
  expect(screen.getByText("2 notes selected")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Add Tag" }));
  userEvent.type(screen.getByPlaceholderText("Enter tag..."), "finals{enter}");

  await waitFor(() => expect(screen.queryByText("2 notes selected")).not.toBeInTheDocument());
  expect(api.put).toHaveBeenCalledTimes(2);
  expect(api.put).toHaveBeenCalledWith("/notes/user/7/1", {
    title: "Optics",
    content: "<p>About Optics</p>",
    category: "ADVANCED_PHYSICS",
    source: "Personal Note",
    isPinned: true,
    isSpecial: false,
    flaggedForReview: false,
    tags: ["exam", "finals"],
  });
});

test("sending selected notes to the review queue flags them and reloads", async () => {
  let flagged = false;
  mockApi(api, {
    "GET /notes/user/7": () => [{ ...inflation, flaggedForReview: flagged }],
    "PATCH /notes/user/7/3/review": () => { flagged = true; return {}; },
  });
  renderPage(<NotesPage />);
  await screen.findByText("About Inflation");

  userEvent.click(card("Inflation"));
  userEvent.click(screen.getByRole("button", { name: "Review Queue" }));
  await waitFor(() => expect(screen.queryByText("1 notes selected")).not.toBeInTheDocument());
  userEvent.click(screen.getByRole("button", { name: "review Notes" }));

  expect(await screen.findByText("About Inflation")).toBeInTheDocument();
});

test("a note can be deleted after confirming", async () => {
  let notes = [optics, inflation];
  mockApi(api, {
    "GET /notes/user/7": () => notes,
    "DELETE /notes/user/7/3": () => { notes = [optics]; return {}; },
  });
  renderPage(<NotesPage />);
  await screen.findByText("About Inflation");

  userEvent.click(within(card("Inflation")).getByRole("button"));
  expect(screen.getByText('Delete "Inflation"?')).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Delete" }));

  await waitFor(() => expect(api.delete).toHaveBeenCalledWith("/notes/user/7/3"));
  await waitFor(() => expect(titles()).toEqual(["Optics"]));
});

test("double-clicking a note edits it, and saving shows the new title", async () => {
  let title = "Inflation";
  mockApi(api, {
    "GET /notes/user/7": () => [note(3, title)],
    "PUT /notes/user/7/3": (body) => { title = body.title; return {}; },
  });
  renderPage(<NotesPage />);
  await screen.findByText("About Inflation");

  userEvent.dblClick(card("Inflation"));
  userEvent.type(screen.getByPlaceholderText("Note Title..."), " and wages");
  userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

  expect(await screen.findByRole("heading", { name: "Inflation and wages" })).toBeInTheDocument();
  expect(screen.queryByText("Editing Note")).not.toBeInTheDocument();
});

test("New Note opens an empty note, and a saved note joins the list", async () => {
  const notes = [];
  mockApi(api, {
    "GET /notes/user/7": () => [...notes],
    "POST /notes/user/7": (body) => { notes.push({ id: 9, ...body }); return {}; },
  });
  renderPage(<NotesPage />);
  expect(await screen.findByText("No notes found. Create your first note!")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "New Note" }));
  userEvent.type(screen.getByPlaceholderText("Note Title..."), "Supply curves");
  userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

  expect(await screen.findByRole("heading", { name: "Supply curves" })).toBeInTheDocument();
  expect(screen.queryByText("Focused Editing")).not.toBeInTheDocument();
});

test("stops loading and stays usable when the notes cannot be fetched", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /notes/user/7": new Error("offline") });
  renderPage(<NotesPage />);

  await waitFor(() => expect(screen.queryByText("Loading notes...")).not.toBeInTheDocument());
  expect(screen.getByRole("button", { name: "New Note" })).toBeEnabled();
  expect(console.error).toHaveBeenCalledWith("Error fetching notes:", expect.any(Error));
});
