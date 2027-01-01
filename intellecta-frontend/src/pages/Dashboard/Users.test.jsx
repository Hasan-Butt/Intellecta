import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import UsersPage from "./Users";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const bilal = { id: 21, username: "bilal", email: "bilal@example.com", role: "STUDENT", status: "Active", hasPassword: true };
const hina = { id: 22, username: "hina", email: "hina@example.com", role: "ADMIN", status: "Inactive", hasPassword: false };

const page = (content, extra = {}) => ({ content, totalElements: content.length, totalPages: 1, ...extra });
const stats = { totalStudents: 9, totalActiveUsers: 6, avgFocusScore: 7.4, userGrowthLabel: "+3 this week" };

const routes = (overrides = {}) => ({ "GET /admin/users": page([bilal, hina]), "GET /admin/users/stats": stats, ...overrides });

async function openMenu(username) {
  const row = await screen.findByRole("row", { name: new RegExp(`${username}@`) });
  userEvent.click(within(row).getByRole("button"));
}

beforeEach(() => logInAs("ADMIN"));

test("lists users with their role and status, and the platform totals", async () => {
  mockApi(api, routes());
  renderPage(<UsersPage />);

  const row = await screen.findByRole("row", { name: /bilal@example.com/ });
  expect(within(row).getByText("STUDENT")).toBeInTheDocument();
  expect(within(row).getByText("Active")).toBeInTheDocument();
  expect(await screen.findByText("+3 this week")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "7.4" })).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "9" })).toBeInTheDocument();
  expect(api.get).toHaveBeenCalledWith("/admin/users", { params: { search: "", page: 0, size: 10 } });
});

test("searching starts again from the first page, and Clear resets it", async () => {
  mockApi(api, routes({ "GET /admin/users": page([bilal], { totalElements: 30, totalPages: 3 }) }));
  renderPage(<UsersPage />);
  await screen.findByText("Page 1 of 3");
  const next = () => screen.getAllByRole("button", { name: "" }).slice(-1)[0];
  userEvent.click(next());
  await screen.findByText("Page 2 of 3");
  expect(api.get).toHaveBeenCalledWith("/admin/users", { params: { search: "", page: 1, size: 10 } });

  userEvent.paste(screen.getByPlaceholderText("Search users..."), "bil");
  userEvent.click(screen.getByRole("button", { name: "Search" }));
  await screen.findByText("Page 1 of 3");
  expect(api.get).toHaveBeenCalledWith("/admin/users", { params: { search: "bil", page: 0, size: 10 } });

  userEvent.click(screen.getByRole("button", { name: "Clear" }));
  expect(screen.getByPlaceholderText("Search users...")).toHaveValue("");
  expect(await screen.findByRole("row", { name: /bilal@/ })).toBeInTheDocument();
});

test("registers a user and reloads the list", async () => {
  let content = [bilal];
  mockApi(api, routes({
    "GET /admin/users": () => page(content),
    "POST /admin/users": (body) => { content = [bilal, { ...body, id: 23, status: "Active" }]; return {}; },
  }));
  renderPage(<UsersPage />);
  await screen.findByRole("row", { name: /bilal@/ });

  userEvent.click(screen.getByRole("button", { name: "Register Student" }));
  userEvent.paste(screen.getByPlaceholderText("Enter username"), "omar");
  userEvent.paste(screen.getByPlaceholderText("Enter email"), "omar@example.com");
  userEvent.paste(screen.getByPlaceholderText("Enter password"), "secret1");
  userEvent.click(screen.getByRole("button", { name: "Register" }));

  expect(await screen.findByRole("row", { name: /omar@example.com/ })).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/admin/users", {
    username: "omar", email: "omar@example.com", password: "secret1", role: "STUDENT",
  });
  expect(screen.getByText("User registered successfully.")).toBeInTheDocument();
  expect(screen.queryByPlaceholderText("Enter username")).not.toBeInTheDocument();
});

test("a refused registration keeps the form open with the reason", async () => {
  mockApi(api, routes({ "POST /admin/users": httpError(409, { message: "Email already in use" }) }));
  renderPage(<UsersPage />);
  await screen.findByRole("row", { name: /bilal@/ });

  userEvent.click(screen.getByRole("button", { name: "Register Student" }));
  userEvent.paste(screen.getByPlaceholderText("Enter username"), "omar");
  userEvent.paste(screen.getByPlaceholderText("Enter email"), "bilal@example.com");
  userEvent.paste(screen.getByPlaceholderText("Enter password"), "secret1");
  userEvent.click(screen.getByRole("button", { name: "Register" }));

  expect(await screen.findByText("Email already in use")).toBeInTheDocument();
  expect(screen.getByPlaceholderText("Enter username")).toHaveValue("omar");
});

test("editing sends the changed role and status", async () => {
  mockApi(api, routes({ "PUT /admin/users/21": {} }));
  renderPage(<UsersPage />);
  await openMenu("bilal");
  userEvent.click(screen.getByRole("button", { name: "Edit" }));
  expect(screen.getByRole("heading", { name: "Edit — bilal" })).toBeInTheDocument();

  const [role, status] = screen.getAllByRole("combobox");
  userEvent.selectOptions(role, "ADMIN");
  userEvent.selectOptions(status, "Inactive");
  userEvent.click(screen.getByRole("button", { name: "Save Changes" }));

  expect(await screen.findByText("User updated successfully.")).toBeInTheDocument();
  expect(api.put).toHaveBeenCalledWith("/admin/users/21", { username: "bilal", role: "ADMIN", status: "Inactive" });
});

test("resetting a password checks both entries before sending", async () => {
  mockApi(api, routes({ "PUT /admin/users/21/password": {} }));
  renderPage(<UsersPage />);
  await openMenu("bilal");
  userEvent.click(screen.getByRole("button", { name: "Reset Password" }));

  userEvent.paste(screen.getByPlaceholderText("Enter new password"), "newpass1");
  userEvent.paste(screen.getByPlaceholderText("Repeat new password"), "newpass2");
  userEvent.click(screen.getByRole("button", { name: "Reset Password" }));
  expect(await screen.findByText("Password confirmation does not match.")).toBeInTheDocument();
  expect(api.put).not.toHaveBeenCalled();

  userEvent.type(screen.getByPlaceholderText("Repeat new password"), "{selectall}newpass1");
  userEvent.click(screen.getByRole("button", { name: "Reset Password" }));
  expect(await screen.findByText("Password reset successfully.")).toBeInTheDocument();
  expect(api.put).toHaveBeenCalledWith("/admin/users/21/password", { password: "newpass1", confirmPassword: "newpass1" });
});

test("a Google-only account has no password to reset", async () => {
  mockApi(api, routes());
  renderPage(<UsersPage />);
  await openMenu("hina");

  expect(screen.getByRole("button", { name: "Edit" })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Reset Password" })).not.toBeInTheDocument();
});

test("deactivating asks first and names the user", async () => {
  mockApi(api, routes({ "DELETE /admin/users/21": {} }));
  renderPage(<UsersPage />);
  await openMenu("bilal");
  userEvent.click(screen.getByRole("button", { name: "Delete" }));
  expect(screen.getByText(/Are you sure you want to deactivate/)).toHaveTextContent("bilal");
  expect(api.delete).not.toHaveBeenCalled();

  userEvent.click(screen.getByRole("button", { name: "Deactivate" }));

  expect(await screen.findByText("bilal has been deactivated.")).toBeInTheDocument();
  expect(api.delete).toHaveBeenCalledWith("/admin/users/21");
});

test("shows an empty result and a failed load", async () => {
  let answer = page([]);
  mockApi(api, routes({ "GET /admin/users": () => answer }));
  renderPage(<UsersPage />);
  expect(await screen.findByText("No users found.")).toBeInTheDocument();

  answer = httpError(500);
  userEvent.type(screen.getByPlaceholderText("Search users..."), "x{enter}");

  expect(await screen.findByText("Failed to load users.")).toBeInTheDocument();
  await waitFor(() => expect(screen.queryByText("Loading users...")).not.toBeInTheDocument());
});

describe("CSV export", () => {
  const { createObjectURL, revokeObjectURL } = window.URL;

  beforeEach(() => {
    window.URL.createObjectURL = jest.fn(() => "blob:users");
    window.URL.revokeObjectURL = jest.fn();
  });

  afterEach(() => Object.assign(window.URL, { createObjectURL, revokeObjectURL }));

  test("downloads users.csv", async () => {
    const click = jest.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function click() {
      expect(this.download).toBe("users.csv");
      expect(this.href).toBe("blob:users");
    });
    mockApi(api, routes({ "GET /admin/users/export": "id,username" }));
    renderPage(<UsersPage />);
    await screen.findByRole("row", { name: /bilal@/ });

    userEvent.click(screen.getByRole("button", { name: "Export CSV" }));

    expect(await screen.findByText("CSV downloaded successfully.")).toBeInTheDocument();
    expect(click).toHaveBeenCalledTimes(1);
  });

  test("reports a failed export", async () => {
    mockApi(api, routes({ "GET /admin/users/export": httpError(500) }));
    renderPage(<UsersPage />);
    await screen.findByRole("row", { name: /bilal@/ });

    userEvent.click(screen.getByRole("button", { name: "Export CSV" }));

    expect(await screen.findByText("Failed to export CSV.")).toBeInTheDocument();
    expect(window.URL.createObjectURL).not.toHaveBeenCalled();
  });
});
