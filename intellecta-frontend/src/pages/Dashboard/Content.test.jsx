import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import ContentPage from "./Content";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const psychology = {
  id: 3, name: "Psychology", code: "PSY-101", description: "Mind and behaviour", iconName: "Brain", bgColor: "bg-purple-50",
  quizCount: 4, topics: [{ id: 30, name: "Memory" }, { id: 31, name: "Attention" }],
};

const routes = (overrides = {}) => ({
  "GET /content/categories": [psychology],
  "GET /content/adaptive-stats": [{ categoryName: "Weak area", totalAttempts: 12, failureRate: 65 }],
  ...overrides,
});

// The icon buttons have no names. In page order: edit category, delete category, then one delete per topic.
const iconButton = (index) => screen.getAllByRole("button", { name: "" })[index];

beforeEach(() => logInAs("ADMIN"));

test("shows categories with their topics, and where students fail", async () => {
  mockApi(api, routes());
  renderPage(<ContentPage />);

  expect(await screen.findByRole("heading", { name: "Psychology" })).toBeInTheDocument();
  expect(screen.getByText("2 Total Titles")).toBeInTheDocument();
  expect(screen.getByText("4 Total Quizzes")).toBeInTheDocument();
  expect(screen.getByText("Memory")).toBeInTheDocument();
  expect(await screen.findByText("65%")).toBeInTheDocument();
  expect(screen.getByText("12 Attempts")).toBeInTheDocument();
});

test("creates a category and shows it", async () => {
  let categories = [];
  mockApi(api, routes({
    "GET /content/categories": () => categories,
    "POST /content/categories": (body) => { categories = [{ ...body, id: 4 }]; return {}; },
  }));
  renderPage(<ContentPage />);

  userEvent.click(screen.getByRole("button", { name: "Create New Category" }));
  userEvent.paste(screen.getByPlaceholderText("e.g. Psychology"), "Databases");
  userEvent.paste(screen.getByPlaceholderText("e.g. CS-101"), "CS-300");
  userEvent.paste(screen.getByPlaceholderText("What is this category about?"), "Tables");
  userEvent.click(screen.getByRole("button", { name: "Create Category" }));

  expect(await screen.findByRole("heading", { name: "Databases" })).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/content/categories", {
    name: "Databases", code: "CS-300", description: "Tables", iconName: "Brain", bgColor: "bg-purple-50",
  });
  expect(screen.queryByRole("button", { name: "Create Category" })).not.toBeInTheDocument();
});

test("editing starts from the saved values and updates that category", async () => {
  mockApi(api, routes({ "PUT /content/categories/3": {} }));
  renderPage(<ContentPage />);
  await screen.findByRole("heading", { name: "Psychology" });

  userEvent.click(iconButton(0));
  expect(screen.getByText("Updating Psychology")).toBeInTheDocument();
  userEvent.type(screen.getByDisplayValue("PSY-101"), "{selectall}PSY-102");
  userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

  await waitFor(() => expect(screen.queryByRole("button", { name: "Save Changes" })).not.toBeInTheDocument());
  expect(api.put).toHaveBeenCalledWith("/content/categories/3", {
    name: "Psychology", code: "PSY-102", description: "Mind and behaviour", iconName: "Brain", bgColor: "bg-purple-50",
  });
});

test("adds a topic to the category it was opened from", async () => {
  mockApi(api, routes({ "POST /content/categories/3/topics": {} }));
  renderPage(<ContentPage />);

  userEvent.click(await screen.findByRole("button", { name: "Append New Topic" }));
  userEvent.paste(screen.getByPlaceholderText("e.g. Advanced Cognition Theory"), "Sleep");
  userEvent.click(screen.getByRole("button", { name: "Append Topic" }));

  await waitFor(() => expect(screen.queryByRole("button", { name: "Append Topic" })).not.toBeInTheDocument());
  expect(api.post).toHaveBeenCalledWith("/content/categories/3/topics", { name: "Sleep" });
});

test("deleting a category needs confirmation", async () => {
  let categories = [psychology];
  mockApi(api, routes({
    "GET /content/categories": () => categories,
    "DELETE /content/categories/3": () => { categories = []; return {}; },
  }));
  renderPage(<ContentPage />);
  await screen.findByRole("heading", { name: "Psychology" });

  userEvent.click(iconButton(1));
  expect(screen.getByRole("heading", { name: "Are you sure?" })).toBeInTheDocument();
  expect(api.delete).not.toHaveBeenCalled();
  userEvent.click(screen.getByRole("button", { name: "Confirm Delete" }));

  await waitFor(() => expect(screen.queryByRole("heading", { name: "Psychology" })).not.toBeInTheDocument());
  expect(api.delete).toHaveBeenCalledWith("/content/categories/3");
  expect(screen.queryByRole("heading", { name: "Are you sure?" })).not.toBeInTheDocument();
});

// /topics/{id} would delete the coverage topic of a student that happens to have the same id.
test("deleting a topic deletes the content topic, not a student's coverage topic", async () => {
  mockApi(api, routes({ "DELETE /content/topics/30": {} }));
  renderPage(<ContentPage />);
  await screen.findByText("Memory");

  userEvent.click(iconButton(2));
  userEvent.click(screen.getByRole("button", { name: "Confirm Delete" }));

  await waitFor(() => expect(screen.queryByRole("heading", { name: "Are you sure?" })).not.toBeInTheDocument());
  expect(api.delete.mock.calls).toEqual([["/content/topics/30"]]);
});

test("cancelling a topic deletion deletes nothing", async () => {
  mockApi(api, routes());
  renderPage(<ContentPage />);
  await screen.findByText("Memory");

  userEvent.click(iconButton(2));
  userEvent.click(screen.getByRole("button", { name: "Cancel" }));

  expect(screen.queryByRole("heading", { name: "Are you sure?" })).not.toBeInTheDocument();
  expect(api.delete).not.toHaveBeenCalled();
});

test("a category that cannot be saved keeps the form open", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "PUT /content/categories/3": httpError(500) }));
  renderPage(<ContentPage />);
  await screen.findByRole("heading", { name: "Psychology" });
  userEvent.click(iconButton(0));
  userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

  await waitFor(() => expect(logged).toHaveBeenCalledWith("Failed to save category:", expect.any(Error)));
  expect(screen.getByDisplayValue("PSY-101")).toBeInTheDocument();
});

test("the page survives when nothing can be loaded", async () => {
  const logged = jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /content/categories": httpError(500), "GET /content/adaptive-stats": httpError(500) }));
  renderPage(<ContentPage />);

  await waitFor(() => expect(logged).toHaveBeenCalledWith("Error fetching content repository:", expect.any(Error)));
  expect(screen.getByText("No failure data available")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Create New Category" })).toBeEnabled();
});
