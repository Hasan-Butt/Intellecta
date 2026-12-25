import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import AdminLecturesPage from "./AdminLecturesPage";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ fire: jest.fn() })); // the real module injects a stylesheet that slows every role query

const graphs = {
  id: 1, title: "Graphs", description: "BFS and DFS", topic: "DSA", orderIndex: 2, published: true,
  youtubeUrl: "https://youtu.be/abcdefghijk", youtubeVideoId: "abcdefghijk", resourceLinks: [{ label: "Slides", url: "https://x.test/s" }],
};
const classes = { ...graphs, id: 2, title: "Classes", topic: "OOP", published: false, resourceLinks: [] };

const routes = (overrides = {}) => ({ "GET /admin/lectures": [graphs, classes], ...overrides });

const urlField = () => screen.getByPlaceholderText("https://www.youtube.com/watch?v=...");
const titleField = () => screen.getByPlaceholderText(/^e.g. Lecture 1/);

beforeEach(() => {
  logInAs("ADMIN");
  Swal.fire.mockResolvedValue({ isConfirmed: true });
});

test("lists lectures with their publishing state", async () => {
  mockApi(api, routes());
  renderPage(<AdminLecturesPage />);

  expect(await screen.findByRole("heading", { name: "Graphs" })).toBeInTheDocument();
  expect(screen.getByRole("img", { name: "Graphs" })).toHaveAttribute("src", expect.stringContaining("abcdefghijk"));
  expect(screen.getByText("1 link")).toBeInTheDocument();
  expect(screen.getByText("Draft")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Unpublish" })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Publish" })).toBeInTheDocument();
});

test("adds a lecture with a resource link", async () => {
  let list = [];
  mockApi(api, routes({
    "GET /admin/lectures": () => list,
    "POST /admin/lectures": (body) => { list = [{ ...classes, ...body, id: 3 }]; return {}; },
  }));
  renderPage(<AdminLecturesPage />);
  expect(await screen.findByRole("heading", { name: "No lectures yet" })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Add first lecture" }));
  userEvent.paste(urlField(), "https://www.youtube.com/watch?v=ZZZZZZZZZZZ");
  userEvent.paste(titleField(), "Trees");
  userEvent.click(screen.getByRole("button", { name: "Add Resource" }));
  userEvent.paste(screen.getByPlaceholderText(/^Label/), "Notes");
  userEvent.paste(screen.getByPlaceholderText("https://..."), "https://x.test/n");
  // the page's own "Add Lecture" button stays behind the window
  userEvent.click(screen.getAllByRole("button", { name: "Add Lecture" })[1]);

  expect(await screen.findByRole("heading", { name: "Trees" })).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/admin/lectures", {
    title: "Trees", description: "", youtubeUrl: "https://www.youtube.com/watch?v=ZZZZZZZZZZZ", topic: "", orderIndex: 0,
    resourceLinks: [{ label: "Notes", url: "https://x.test/n" }],
  });
  expect(screen.queryByRole("heading", { name: "Add New Lecture" })).not.toBeInTheDocument();
});

test("checks the title and the YouTube link before sending", async () => {
  mockApi(api, routes({ "GET /admin/lectures": [] }));
  renderPage(<AdminLecturesPage />);
  userEvent.click(await screen.findByRole("button", { name: "Add first lecture" }));
  const save = () => userEvent.click(screen.getAllByRole("button", { name: "Add Lecture" })[1]);

  save();
  expect(screen.getByText("Title is required.")).toBeInTheDocument();
  userEvent.paste(titleField(), "Trees");
  save();
  expect(screen.getByText("YouTube URL is required.")).toBeInTheDocument();
  userEvent.paste(urlField(), "https://vimeo.com/123");
  save();
  expect(screen.getByText(/Couldn't extract a video ID/)).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();
});

test("editing starts from the saved lecture and shows the server's objection", async () => {
  mockApi(api, routes({ "PUT /admin/lectures/1": httpError(400, { message: "Title too long" }) }));
  renderPage(<AdminLecturesPage />);
  await screen.findByRole("heading", { name: "Graphs" });

  userEvent.click(screen.getAllByTitle("Edit")[0]);
  expect(titleField()).toHaveValue("Graphs");
  expect(screen.getByDisplayValue("Slides")).toBeInTheDocument();
  userEvent.type(titleField(), " II");
  userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

  expect(await screen.findByText("Title too long")).toBeInTheDocument();
  expect(titleField()).toHaveValue("Graphs II");
  expect(api.put).toHaveBeenCalledWith("/admin/lectures/1", expect.objectContaining({ title: "Graphs II", orderIndex: 2 }));
});

test("publishing swaps in the lecture the server returns", async () => {
  mockApi(api, routes({ "PATCH /admin/lectures/2/toggle-publish": { ...classes, published: true } }));
  renderPage(<AdminLecturesPage />);
  await screen.findByRole("heading", { name: "Classes" });

  userEvent.click(screen.getByRole("button", { name: "Publish" }));

  await waitFor(() => expect(screen.getAllByRole("button", { name: "Unpublish" })).toHaveLength(2));
  expect(screen.queryByText("Draft")).not.toBeInTheDocument();
});

test("deletes only after confirmation", async () => {
  mockApi(api, routes({ "DELETE /admin/lectures/1": {} }));
  renderPage(<AdminLecturesPage />);
  await screen.findByRole("heading", { name: "Graphs" });

  Swal.fire.mockResolvedValueOnce({ isConfirmed: false });
  userEvent.click(screen.getAllByTitle("Delete")[0]);
  await waitFor(() => expect(Swal.fire).toHaveBeenCalledTimes(1));
  expect(api.delete).not.toHaveBeenCalled();

  userEvent.click(screen.getAllByTitle("Delete")[0]);
  await waitFor(() => expect(screen.queryByRole("heading", { name: "Graphs" })).not.toBeInTheDocument());
  expect(api.delete).toHaveBeenCalledWith("/admin/lectures/1");
  expect(screen.getByRole("heading", { name: "Classes" })).toBeInTheDocument();
});

test("a failed delete keeps the lecture and says so", async () => {
  mockApi(api, routes({ "DELETE /admin/lectures/1": httpError(500) }));
  renderPage(<AdminLecturesPage />);
  await screen.findByRole("heading", { name: "Graphs" });

  userEvent.click(screen.getAllByTitle("Delete")[0]);

  expect(await screen.findByText("Failed to delete lecture.")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Graphs" })).toBeInTheDocument();
});

test("a failed load says so", async () => {
  mockApi(api, routes({ "GET /admin/lectures": httpError(500) }));
  renderPage(<AdminLecturesPage />);

  expect(await screen.findByText("Failed to load lectures.")).toBeInTheDocument();
});
