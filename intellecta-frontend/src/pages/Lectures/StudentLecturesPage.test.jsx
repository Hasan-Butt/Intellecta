import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import StudentLecturesPage from "./StudentLecturesPage";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ __esModule: true, default: { fire: jest.fn() } }));

const intro = {
  id: 1, title: "Intro to OOP", topic: "OOP", youtubeVideoId: "aaaaaaaaaaa", description: "Classes and objects",
  resourceLinks: [{ label: "Slides", url: "https://files.test/slides.pdf" }],
};
const recursion = { id: 2, title: "Recursion", youtubeVideoId: "bbbbbbbbbbb", description: "", resourceLinks: [] };
// Same id as a course lecture: the two kinds are numbered separately.
const myVideo = {
  id: 1, title: "My React video", youtubeVideoId: "ccccccccccc", studentOwned: true, progressPct: 40,
  youtubeUrl: "https://youtu.be/ccccccccccc", description: "Hooks",
};

function routes(overrides = {}) {
  return {
    "GET /lectures": [intro, recursion],
    "GET /lectures/my": [myVideo],
    "GET /lectures/progress": { 2: 95 },
    ...overrides,
  };
}

const playing = (title) => screen.findByRole("heading", { level: 2, name: title });

// Stands in for the YouTube script, which the page would otherwise download.
let player;
beforeEach(() => {
  logInAs("STUDENT");
  window.YT = {
    Player: function (element, options) {
      player = { ...options, position: 0 };
      this.getCurrentTime = () => player.position;
      this.getDuration = () => 200;
      this.destroy = () => {};
    },
  };
});

afterEach(() => {
  delete window.YT;
  jest.useRealTimers();
});

test("lists course and personal lectures with saved progress and plays the first", async () => {
  mockApi(api, routes());
  renderPage(<StudentLecturesPage />);

  await playing("Intro to OOP");
  expect(player.videoId).toBe("aaaaaaaaaaa");
  expect(screen.getByText("Classes and objects")).toBeInTheDocument();
  expect(screen.getByText("Lecture 1 of 3")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: /2\. Recursion.*Watched/ })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: /3\. My React video.*40%/ })).toBeInTheDocument();
  expect(screen.getByText("1/3 Completed")).toBeInTheDocument();
});

test("moves between lectures with the playlist and Previous / Next", async () => {
  mockApi(api, routes());
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");
  expect(screen.getByRole("button", { name: "Previous" })).toBeDisabled();

  userEvent.click(screen.getByRole("button", { name: "Next" }));
  await playing("Recursion");
  expect(screen.getByText("No description available for this lecture.")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: /My React video/ }));
  await playing("My React video");
  expect(player.videoId).toBe("ccccccccccc");
  expect(screen.getByRole("button", { name: "Next" })).toBeDisabled();
});

test("the resources tab links to the lecture's files", async () => {
  mockApi(api, routes());
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");

  userEvent.click(screen.getByRole("button", { name: "resources" }));

  expect(screen.getByRole("link", { name: "Slides" })).toHaveAttribute("href", "https://files.test/slides.pdf");
});

test("saves watch progress while playing and marks a finished lecture complete", async () => {
  jest.useFakeTimers();
  mockApi(api, routes({ "POST /lectures/1/progress": {} }));
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");

  act(() => player.events.onStateChange({ data: 1 })); // playing
  player.position = 60;
  act(() => { jest.advanceTimersByTime(5000); });
  expect(api.post).toHaveBeenLastCalledWith("/lectures/1/progress", { progressPct: 30 });

  player.position = 64; // 32%: less than 5 points more, not worth a request
  act(() => { jest.advanceTimersByTime(5000); });
  expect(api.post).toHaveBeenCalledTimes(1);

  act(() => player.events.onStateChange({ data: 0 })); // ended
  expect(api.post).toHaveBeenLastCalledWith("/lectures/1/progress", { progressPct: 100 });
  expect(screen.getByText("Completed")).toBeInTheDocument();
  expect(screen.getByText("2/3 Completed")).toBeInTheDocument();
});

test("progress on a personal video is saved to that video", async () => {
  mockApi(api, routes({ "POST /lectures/my/1/progress": {} }));
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");
  userEvent.click(screen.getByRole("button", { name: /My React video/ }));
  await playing("My React video");

  act(() => player.events.onStateChange({ data: 0 }));

  expect(api.post).toHaveBeenCalledTimes(1);
  expect(api.post).toHaveBeenCalledWith("/lectures/my/1/progress", { progressPct: 100 });
});

test("a personal video can be added once its link is valid", async () => {
  const mine = [];
  mockApi(api, routes({
    "GET /lectures/my": () => [...mine],
    "POST /lectures/my": (body) => { mine.push({ ...myVideo, ...body, id: 8 }); return {}; },
  }));
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");

  userEvent.click(screen.getByRole("button", { name: "Add My Video" }));
  userEvent.type(screen.getByPlaceholderText("e.g. React Hooks Deep Dive"), "Graphs");
  const link = screen.getByPlaceholderText(/youtube\.com/);
  userEvent.type(link, "https://example.com/video");
  userEvent.click(screen.getByRole("button", { name: "Add to My Playlist" }));
  expect(screen.getByText(/Couldn't extract a video ID/)).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();

  userEvent.clear(link);
  userEvent.type(link, "https://youtu.be/ddddddddddd");
  userEvent.click(screen.getByRole("button", { name: "Add to My Playlist" }));

  expect(await screen.findByRole("button", { name: /3\. Graphs/ })).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/lectures/my", {
    title: "Graphs", description: "", youtubeUrl: "https://youtu.be/ddddddddddd", topic: "",
  });
});

test("a video the server refuses shows the reason and keeps the form open", async () => {
  mockApi(api, routes({ "POST /lectures/my": httpError(400, { message: "Video already in your playlist" }) }));
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");

  userEvent.click(screen.getByRole("button", { name: "Add My Video" }));
  userEvent.type(screen.getByPlaceholderText("e.g. React Hooks Deep Dive"), "Graphs");
  userEvent.type(screen.getByPlaceholderText(/youtube\.com/), "https://youtu.be/ddddddddddd");
  userEvent.click(screen.getByRole("button", { name: "Add to My Playlist" }));

  expect(await screen.findByText("Video already in your playlist")).toBeInTheDocument();
  expect(screen.getByPlaceholderText("e.g. React Hooks Deep Dive")).toHaveValue("Graphs");
});

test("a personal video is removed only after confirming", async () => {
  mockApi(api, routes({ "DELETE /lectures/my/1": {} }));
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");

  Swal.fire.mockResolvedValueOnce({ isConfirmed: false });
  userEvent.click(screen.getByTitle("Remove my video"));
  await waitFor(() => expect(Swal.fire).toHaveBeenCalledTimes(1));
  expect(api.delete).not.toHaveBeenCalled();

  Swal.fire.mockResolvedValueOnce({ isConfirmed: true });
  userEvent.click(screen.getByTitle("Remove my video"));
  await waitFor(() => expect(screen.queryByText(/My React video/)).not.toBeInTheDocument());
  expect(api.delete).toHaveBeenCalledWith("/lectures/my/1");
  // The course lecture with the same id is still there and still playing.
  expect(screen.getByRole("heading", { level: 2, name: "Intro to OOP" })).toBeInTheDocument();
});

test("notes written beside a lecture are saved to Notes", async () => {
  mockApi(api, routes({ "POST /notes/user/7": {} }));
  renderPage(<StudentLecturesPage />);
  await playing("Intro to OOP");
  const jotter = screen.getByPlaceholderText("Jot down key formulas or insights...");

  userEvent.type(jotter, "Encapsulation hides state");
  userEvent.click(screen.getByRole("button", { name: "Save to Notes" }));
  expect(screen.getByDisplayValue("Lecture Note – Intro to OOP")).toBeInTheDocument();
  // The dialog's button comes after the panel's.
  userEvent.click(screen.getAllByRole("button", { name: "Save to Notes" }).pop());

  await waitFor(() => expect(jotter).toHaveValue(""));
  expect(api.post).toHaveBeenCalledWith("/notes/user/7", {
    title: "Lecture Note – Intro to OOP",
    content: "Encapsulation hides state",
    source: "Lecture",
  });
});

test("invites the student to add a video when there are none", async () => {
  mockApi(api, routes({ "GET /lectures": [], "GET /lectures/my": [], "GET /lectures/progress": {} }));
  renderPage(<StudentLecturesPage />);

  expect(await screen.findByText("No lectures available yet")).toBeInTheDocument();
  userEvent.click(screen.getByRole("button", { name: "Add My First Video" }));
  expect(screen.getByRole("heading", { name: "Add My Video" })).toBeInTheDocument();
});

test("says so when the lectures cannot be loaded", async () => {
  mockApi(api, routes({ "GET /lectures": new Error("offline") }));
  renderPage(<StudentLecturesPage />);

  expect(await screen.findByText("Failed to load lectures.")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Add My Video" })).toBeEnabled();
});
