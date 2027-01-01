/* eslint-disable testing-library/no-container, testing-library/no-node-access -- the page has controls with no label or role */
import { fireEvent, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import NewNote from "./NewNote";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const onClose = jest.fn();
const onSaved = jest.fn();
const open = (props) => renderPage(<NewNote isOpen onClose={onClose} onSaved={onSaved} {...props} />);
const save = () => userEvent.click(screen.getByRole("button", { name: "Save Changes" }));
const editorOf = (container) => container.querySelector("[contenteditable]");
const savedNote = () => api.post.mock.calls.find(([url]) => url === "/notes/user/7")[1];

beforeEach(() => {
  logInAs("STUDENT");
  // Rich text commands do not exist in jsdom.
  document.execCommand = jest.fn();
  document.queryCommandState = jest.fn(() => false);
});

test("renders nothing while closed", () => {
  mockApi(api);
  open({ isOpen: false });
  expect(screen.queryByPlaceholderText("Note Title...")).not.toBeInTheDocument();
});

test("saves the title, category and tags", async () => {
  mockApi(api, { "POST /notes/user/7": {} });
  open();

  userEvent.type(screen.getByPlaceholderText("Note Title..."), "Sorting");
  userEvent.click(screen.getByRole("button", { name: "Select Category" }));
  userEvent.click(screen.getByRole("button", { name: "Comp Sci" }));
  for (const tag of ["exam", "week 2", "exam"]) {
    userEvent.click(screen.getByRole("button", { name: "+ Add Tag" }));
    userEvent.type(screen.getByPlaceholderText("tag..."), `${tag}{enter}`);
  }
  save();

  await waitFor(() => expect(onSaved).toHaveBeenCalled());
  expect(savedNote()).toEqual({
    title: "Sorting",
    content: "",
    category: "COMP_SCI",
    tags: ["exam", "week 2"], // the repeated tag is ignored
    isPinned: false,
    isSpecial: false,
    flaggedForReview: false,
    source: "Comp Sci Study Session",
  });
});

test("a sanctuary entry starts from the template", async () => {
  mockApi(api, { "POST /notes/user/7": {} });
  const { container } = open({ isSanctuaryMode: true });

  await waitFor(() => expect(editorOf(container)).toHaveTextContent("The Core Thesis"));
  save();

  await waitFor(() => expect(onSaved).toHaveBeenCalled());
  expect(savedNote()).toMatchObject({
    title: "New Sanctuary Entry",
    tags: ["Mastery"],
    isSpecial: true,
    category: null,
    source: "Personal Note",
  });
  expect(savedNote().content).toContain("Key Equations or Frameworks");
});

test("does not save a note without a title", () => {
  mockApi(api);
  open();

  save();

  expect(api.post).not.toHaveBeenCalled();
});

test("an uploaded image is previewed and inserted into the note", async () => {
  jest.spyOn(global, "fetch").mockResolvedValue({ ok: true });
  mockApi(api, { "POST /uploadthing/presign": [{ presignedUrl: "https://upload.test/put", fileUrl: "https://files.test/graph.png" }] });
  const { container } = open();

  userEvent.upload(container.querySelector('input[type="file"]'), new File(["x"], "graph.png", { type: "image/png" }));

  expect(await screen.findByRole("img", { name: "preview" })).toHaveAttribute("src", "https://files.test/graph.png");
  expect(document.execCommand).toHaveBeenCalledWith("insertHTML", false, expect.stringContaining('src="https://files.test/graph.png"'));
});

test("the bold button formats the selection and shows as active", () => {
  mockApi(api);
  document.queryCommandState.mockImplementation((command) => command === "bold");
  open();

  // The toolbar acts on mouse down, before the editor loses its selection.
  fireEvent.mouseDown(screen.getByTitle("Bold"));

  expect(document.execCommand).toHaveBeenCalledWith("bold", false, null);
  expect(screen.getByTitle("Bold")).toHaveClass("bg-purple-100");
  expect(screen.getByTitle("Italic")).not.toHaveClass("bg-purple-100");
});

test("tells the student when saving fails and keeps the note open", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  jest.spyOn(window, "alert").mockImplementation(() => {});
  mockApi(api, { "POST /notes/user/7": new Error("offline") });
  open();

  userEvent.type(screen.getByPlaceholderText("Note Title..."), "Sorting");
  save();

  await waitFor(() => expect(window.alert).toHaveBeenCalledWith("Could not save note."));
  expect(onSaved).not.toHaveBeenCalled();
  expect(screen.getByPlaceholderText("Note Title...")).toHaveValue("Sorting");
});
