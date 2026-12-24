import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import ClassroomCard from "./ClassroomCard";
import SettingsPage from "./SettingsPage";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("sweetalert2", () => ({ __esModule: true, default: { fire: jest.fn() } }));

const connected = { configured: true, status: "CONNECTED", lastSyncedAt: null };
const disconnected = { configured: true, status: "NOT_CONNECTED", lastSyncedAt: null };
const syncResult = {
  coursesAdded: 1, deadlinesAdded: 3, deadlinesUpdated: 0, coursesWithoutAccess: 0, syncedAt: "2027-03-01T10:00:00Z",
};

const button = (name) => screen.findByRole("button", { name });

beforeEach(() => logInAs("STUDENT"));

test("sends the student to Google to connect", async () => {
  mockApi(api, {
    "GET /classroom/status": disconnected,
    "POST /classroom/connect": { url: "https://accounts.google.com/consent" },
  });
  const redirect = jest.fn();
  render(<ClassroomCard redirect={redirect} />);

  userEvent.click(await button("Connect"));

  await waitFor(() => expect(redirect).toHaveBeenCalledWith("https://accounts.google.com/consent"));
  expect(screen.queryByRole("button", { name: "Disconnect" })).not.toBeInTheDocument();
});

test("syncs with the browser's time zone and reports what changed", async () => {
  mockApi(api, { "GET /classroom/status": connected, "POST /classroom/sync": syncResult });
  render(<ClassroomCard />);
  expect(await screen.findByText(/Not synced yet/)).toBeInTheDocument();

  userEvent.click(await button("Sync now"));

  expect(await screen.findByRole("status")).toHaveTextContent("1 course added, 3 deadlines added.");
  expect(screen.getByText(/Last synced/)).toBeInTheDocument();
  expect(api.post.mock.calls[0][1]).toEqual({ timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone });
});

test("says so when a sync finds nothing new, and names courses Google withheld", async () => {
  mockApi(api, {
    "GET /classroom/status": connected,
    "POST /classroom/sync": { ...syncResult, coursesAdded: 0, deadlinesAdded: 0, coursesWithoutAccess: 2 },
  });
  render(<ClassroomCard />);
  userEvent.click(await button("Sync now"));

  const status = await screen.findByRole("status");
  expect(status).toHaveTextContent("Everything is already up to date.");
  expect(status).toHaveTextContent("coursework of 2 courses");
});

test("offers to reconnect when access was revoked", async () => {
  let current = connected;
  mockApi(api, {
    "GET /classroom/status": () => current,
    "POST /classroom/sync": () => {
      current = { ...connected, status: "NEEDS_RECONNECT" };
      return httpError(409, { error: "CLASSROOM_NEEDS_RECONNECT", message: "Please reconnect." });
    },
  });
  render(<ClassroomCard />);
  userEvent.click(await button("Sync now"));

  expect(await button("Reconnect")).toBeInTheDocument();
  expect(screen.getByText("Please reconnect.")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Sync now" })).not.toBeInTheDocument();
});

test("disconnects only after confirming", async () => {
  mockApi(api, { "GET /classroom/status": connected, "DELETE /classroom": {} });
  Swal.fire.mockResolvedValueOnce({ isConfirmed: false }).mockResolvedValueOnce({ isConfirmed: true });
  render(<ClassroomCard />);

  userEvent.click(await button("Disconnect"));
  await waitFor(() => expect(Swal.fire).toHaveBeenCalledTimes(1));
  expect(api.delete).not.toHaveBeenCalled();

  userEvent.click(await button("Disconnect"));
  expect(await button("Connect")).toBeInTheDocument();
  expect(api.delete).toHaveBeenCalledWith("/classroom");
});

test("offers nothing to click when the server has no Google credentials", async () => {
  mockApi(api, { "GET /classroom/status": { ...disconnected, configured: false } });
  render(<ClassroomCard />);
  expect(await screen.findByText(/not available on this server/)).toBeInTheDocument();
  expect(screen.queryByRole("button")).not.toBeInTheDocument();
});

test("the settings page opens on the integrations tab from its link", async () => {
  mockApi(api, { "GET /classroom/status": connected });
  renderPage(<SettingsPage />, { route: "/settings?tab=integrations" });
  expect(await button("Sync now")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Save Changes" })).not.toBeInTheDocument();
});
