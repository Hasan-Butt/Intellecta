/* eslint-disable testing-library/no-container, testing-library/no-node-access -- the page has controls with no label or role */
import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import SubjectFolderpage from "./SubjectFolderpage";
import api from "../../services/api";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ __esModule: true, default: { fire: jest.fn() } }));

const physics = { id: 1, name: "Physics", semester: "Semester 1", documentCount: 2 };
const biology = { id: 2, name: "Biology", semester: "Semester 2", documentCount: 0 };

const optics = {
  id: 10, fileName: "optics.pdf", fileType: "pdf", fileSize: 100, tags: ["exam"],
  uploadDate: "2026-02-10T12:00:00", fileUrl: "https://files.test/optics.pdf",
};
const waves = { ...optics, id: 11, fileName: "a-waves.pdf", fileSize: 900, tags: [], uploadDate: "2026-01-10T12:00:00" };

function routes(overrides = {}) {
  return {
    "GET /subjects/user/7": [physics, biology],
    "GET /documents/user/7/subject": [waves, optics],
    ...overrides,
  };
}

const row = (fileName) => screen.getByText(fileName).closest(".group");
const fileNames = () => screen.getAllByText(/\.pdf$/).map((el) => el.textContent);
const queryOf = (path) => api.get.mock.calls.filter(([url]) => url === path).map(([, config]) => config.params);

beforeEach(() => {
  logInAs("STUDENT");
  window.open = jest.fn();
});

test("opens the first subject and lists its files, newest first", async () => {
  mockApi(api, routes());
  renderPage(<SubjectFolderpage />);

  await screen.findByText("optics.pdf");
  expect(fileNames()).toEqual(["optics.pdf", "a-waves.pdf"]);
  expect(screen.getByText("Physics")).toBeInTheDocument();
  expect(screen.getByText("Feb 10, 2026")).toBeInTheDocument();
  expect(queryOf("/documents/user/7/subject")[0]).toEqual({ subject: "Physics" });
});

test("files can be sorted by name", async () => {
  mockApi(api, routes());
  renderPage(<SubjectFolderpage />);
  await screen.findByText("optics.pdf");

  userEvent.click(screen.getByRole("button", { name: "Date" }));
  userEvent.click(screen.getByRole("button", { name: "Name" }));

  expect(fileNames()).toEqual(["a-waves.pdf", "optics.pdf"]);
});

test("choosing a subject in the folder tree loads its files", async () => {
  mockApi(api, routes());
  renderPage(<SubjectFolderpage />);
  await screen.findByText("optics.pdf");
  api.get.mockClear();

  userEvent.click(screen.getByRole("button", { name: "Folders" }));
  userEvent.click(screen.getByRole("button", { name: "Semester 2" }));
  userEvent.click(screen.getByRole("button", { name: /^Biology/ }));

  await waitFor(() => expect(queryOf("/documents/user/7/subject")).toEqual([{ subject: "Biology" }]));
});

test("searching asks the server within the open subject", async () => {
  mockApi(api, routes({ "GET /documents/user/7/search": [waves] }));
  renderPage(<SubjectFolderpage />);
  await screen.findByText("optics.pdf");

  fireEvent.change(screen.getByPlaceholderText("Search by Filename or tag..."), { target: { value: "wav" } });

  await waitFor(() => expect(screen.queryByText("optics.pdf")).not.toBeInTheDocument());
  expect(screen.getByText("a-waves.pdf")).toBeInTheDocument();
  expect(queryOf("/documents/user/7/search")).toEqual([{ q: "wav", subject: "Physics" }]);
});

test("creating a folder saves it and opens it", async () => {
  const subjects = [physics];
  mockApi(api, routes({
    "GET /subjects/user/7": () => [...subjects],
    "GET /documents/user/7/subject": [],
    "POST /subjects/user/7": (body) => { const made = { id: 3, ...body }; subjects.push(made); return made; },
  }));
  renderPage(<SubjectFolderpage />);
  await screen.findByText(/No files in Physics yet/);

  userEvent.click(screen.getByRole("button", { name: "New Folder" }));
  expect(screen.getByRole("button", { name: "Create Folder" })).toBeDisabled();
  userEvent.type(screen.getByPlaceholderText("e.g. Physics, Mathematics..."), "Chemistry");
  userEvent.selectOptions(screen.getByRole("combobox"), "Semester 3");
  userEvent.click(screen.getByRole("button", { name: "Create Folder" }));

  expect(await screen.findByText(/No files in Chemistry yet/)).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/subjects/user/7", expect.objectContaining({ name: "Chemistry", semester: "Semester 3" }));
  await waitFor(() => expect(screen.queryByText("New Subject Folder")).not.toBeInTheDocument());
});

test("uploading a file stores it, registers it and suggests a tag", async () => {
  jest.spyOn(global, "fetch").mockResolvedValue({ ok: true });
  const files = [];
  mockApi(api, routes({
    "GET /documents/user/7/subject": () => [...files],
    "POST /uploadthing/presign": [{ presignedUrl: "https://upload.test/put", fileUrl: "https://files.test/new.pdf" }],
    "POST /documents/register/user/7": (body) => { const made = { id: 12, tags: [], ...body }; files.push(made); return made; },
    "PUT /documents/user/7/12/tags": {},
  }));
  const { container } = renderPage(<SubjectFolderpage />);
  await screen.findByText(/No files in Physics yet/);

  const file = new File(["notes"], "lecture_notes.pdf", { type: "application/pdf" });
  userEvent.upload(container.querySelector("#file-input-hidden"), file);

  expect(await screen.findByText("lecture_notes.pdf")).toBeInTheDocument();
  expect(global.fetch).toHaveBeenCalledWith("https://upload.test/put", expect.objectContaining({ method: "PUT" }));
  expect(api.post).toHaveBeenCalledWith("/documents/register/user/7", {
    fileUrl: "https://files.test/new.pdf",
    fileName: "lecture_notes.pdf",
    fileType: "pdf",
    fileSize: 5,
    subject: "Physics",
    semester: "Semester 1",
  });

  expect(await screen.findByText("Lecture Notes")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Accept" }));
  await waitFor(() => expect(api.put).toHaveBeenCalledWith("/documents/user/7/12/tags", { tags: ["Lecture Notes"] }));
});

test("an unsupported file is skipped without uploading", async () => {
  mockApi(api, routes());
  const { container } = renderPage(<SubjectFolderpage />);
  await screen.findByText("optics.pdf");

  // The accept attribute can be bypassed, for example by dropping the file.
  fireEvent.change(container.querySelector("#file-input-hidden"), {
    target: { files: [new File(["x"], "virus.exe", { type: "application/x-msdownload" })] },
  });

  await waitFor(() => expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ title: "Skipped" })));
  expect(await screen.findByText("optics.pdf")).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();
});

test("a tag can be added to a file", async () => {
  mockApi(api, routes({ "PUT /documents/user/7/10/tags": {} }));
  renderPage(<SubjectFolderpage />);
  await screen.findByText("optics.pdf");

  // Buttons in the row: add tag, delete.
  userEvent.click(within(row("optics.pdf")).getAllByRole("button")[0]);
  userEvent.type(screen.getByPlaceholderText("tag…"), "week 3{enter}");

  await waitFor(() => expect(api.put).toHaveBeenCalledWith("/documents/user/7/10/tags", { tags: ["exam", "week 3"] }));
  expect(window.open).not.toHaveBeenCalled();
});

test("deleting a file asks first and then removes it", async () => {
  let files = [waves, optics];
  mockApi(api, routes({
    "GET /documents/user/7/subject": () => files,
    "DELETE /documents/user/7/10": () => { files = [waves]; return {}; },
  }));
  renderPage(<SubjectFolderpage />);
  await screen.findByText("optics.pdf");

  userEvent.click(within(row("optics.pdf")).getAllByRole("button")[1]);
  expect(screen.getByText('Delete "optics.pdf"?')).toBeInTheDocument();
  expect(api.delete).not.toHaveBeenCalled();
  userEvent.click(screen.getByRole("button", { name: "Delete" }));

  await waitFor(() => expect(screen.queryByText("optics.pdf")).not.toBeInTheDocument());
  expect(await screen.findByText("a-waves.pdf")).toBeInTheDocument();
});

test("opening a file opens its link and remembers it as recently viewed", async () => {
  mockApi(api, routes());
  const { unmount } = renderPage(<SubjectFolderpage />);
  userEvent.click(await screen.findByText("optics.pdf"));
  expect(window.open).toHaveBeenCalledWith("https://files.test/optics.pdf", "_blank");
  unmount();

  mockApi(api, routes({ "GET /documents/user/7/subject": [] }));
  renderPage(<SubjectFolderpage />);
  await screen.findByText(/No files in Physics yet/);
  expect(screen.getByText("optics.pdf")).toBeInTheDocument();
  expect(screen.getByText("Just now")).toBeInTheDocument();
});

test.each([
  ["there are no subjects", []],
  ["the subjects cannot be loaded", new Error("offline")],
])("asks for a folder before uploading when %s", async (_, subjects) => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /subjects/user/7": subjects }));
  const { container } = renderPage(<SubjectFolderpage />);

  expect(await screen.findByText("Create a folder first, then upload files.")).toBeInTheDocument();
  userEvent.upload(container.querySelector("#file-input-hidden"), new File(["x"], "a.pdf", { type: "application/pdf" }));

  expect(Swal.fire).toHaveBeenCalledWith(expect.objectContaining({ text: "Please select a subject folder first." }));
  expect(api.post).not.toHaveBeenCalled();
});
