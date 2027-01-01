/* eslint-disable testing-library/no-container, testing-library/no-node-access -- the page has controls with no label or role */
import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import EditNote from "./EditNote";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ __esModule: true, default: { fire: jest.fn() } }));

const note = {
  id: 5,
  title: "Kinematics",
  content: "<p>v = u + at</p>",
  category: "ADVANCED_PHYSICS",
  source: "Lecture",
  tags: ["exam", "formula"],
  isPinned: true,
  isSpecial: false,
  flaggedForReview: true,
};

const onClose = jest.fn();
const onSaved = jest.fn();

async function open(overrides = {}) {
  const view = renderPage(<EditNote isOpen note={{ ...note, ...overrides }} onClose={onClose} onSaved={onSaved} />);
  const editor = view.container.querySelector("[contenteditable]");
  await waitFor(() => expect(editor).not.toBeEmptyDOMElement());
  return editor;
}
const save = () => userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

beforeEach(() => {
  logInAs("STUDENT");
  document.queryCommandState = jest.fn(() => false); // does not exist in jsdom
});

test("opens with the note's title, category, tags and content", async () => {
  mockApi(api);
  const editor = await open();

  expect(screen.getByPlaceholderText("Note Title...")).toHaveValue("Kinematics");
  expect(screen.getByRole("button", { name: "Advanced Physics" })).toBeInTheDocument();
  expect(screen.getByText("#exam")).toBeInTheDocument();
  expect(editor).toHaveTextContent("v = u + at");
});

test("saves the edits and leaves the note's other flags alone", async () => {
  mockApi(api, { "PUT /notes/user/7/5": {} });
  const editor = await open();

  userEvent.type(screen.getByPlaceholderText("Note Title..."), " basics");
  userEvent.click(screen.getByRole("button", { name: "Advanced Physics" }));
  userEvent.click(screen.getByRole("button", { name: "Literature" }));
  userEvent.click(screen.getByText("#exam").querySelector("svg"));
  userEvent.click(screen.getByRole("button", { name: "+ Add Tag" }));
  userEvent.type(screen.getByPlaceholderText("tag..."), "week 1{enter}");
  editor.innerHTML = "<p>s = ut</p>";
  save();

  await waitFor(() => expect(onSaved).toHaveBeenCalled());
  expect(api.put).toHaveBeenCalledWith("/notes/user/7/5", {
    title: "Kinematics basics",
    content: "<p>s = ut</p>",
    category: "LITERATURE",
    source: "Lecture",
    isPinned: true,
    isSpecial: false,
    flaggedForReview: true,
    tags: ["formula", "week 1"],
  });
});

test("the delete buttons it adds to images are not saved with the note", async () => {
  mockApi(api, { "PUT /notes/user/7/5": {} });
  const editor = await open({ content: '<p>graph</p><img src="https://files.test/a.png"><img src="https://files.test/b.png">' });

  // Removes the first image, keeps the second.
  userEvent.click(screen.getAllByRole("button", { name: "✕" })[0]);
  expect(editor.querySelectorAll("img")).toHaveLength(1);
  save();

  await waitFor(() => expect(onSaved).toHaveBeenCalled());
  const { content } = api.put.mock.calls[0][1];
  expect(content).toContain("https://files.test/b.png");
  expect(content).not.toContain("https://files.test/a.png");
  expect(content).not.toContain("image-delete-btn");
  expect(content).not.toContain("image-wrapper");
});

test("does not save a note without a title", async () => {
  mockApi(api);
  await open();

  userEvent.clear(screen.getByPlaceholderText("Note Title..."));
  save();

  expect(api.put).not.toHaveBeenCalled();
});

test("reports a failed save and lets the student try again", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "PUT /notes/user/7/5": new Error("offline") });
  await open();

  userEvent.type(screen.getByPlaceholderText("Note Title..."), "!");
  save();

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ text: "Could not save changes." })));
  expect(await screen.findByRole("button", { name: "Save Changes" })).toBeEnabled();
  expect(screen.getByPlaceholderText("Note Title...")).toHaveValue("Kinematics!");
  expect(onSaved).not.toHaveBeenCalled();
});
