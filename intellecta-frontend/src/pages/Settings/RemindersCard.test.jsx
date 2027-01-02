import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import InstallCard from "./InstallCard";
import RemindersCard from "./RemindersCard";
import api from "../../services/api";
import * as pwa from "../../utils/pwa";
import { httpError, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");
jest.mock("../../utils/pwa", () => ({
  ...jest.requireActual("../../utils/pwa"),
  isPushSupported: jest.fn(),
  getPushSubscription: jest.fn(),
  subscribeToPush: jest.fn(),
  unsubscribeFromPush: jest.fn(),
}));

const endpoint = "https://fcm.googleapis.com/fcm/send/abc";
const subscription = { endpoint, toJSON: () => ({ endpoint, keys: { p256dh: "key", auth: "secret" } }) };
const saved = { studyBlocks: true, reviews: false, exams: true, remindAt: "18:30:00" };

function openCard({ on = false, ...routes } = {}) {
  pwa.getPushSubscription.mockResolvedValue(on ? subscription : null);
  mockApi(api, {
    "GET /reminders": { publicKey: "server-key" },
    "POST /reminders/device/find": on ? saved : "",
    "PUT /reminders/device": "",
    "POST /reminders/device/remove": "",
    ...routes,
  });
  renderPage(<RemindersCard />);
}

beforeEach(() => {
  pwa.isPushSupported.mockReturnValue(true);
  pwa.subscribeToPush.mockResolvedValue(subscription);
  pwa.unsubscribeFromPush.mockResolvedValue();
});

test("nothing is requested until the student turns reminders on", async () => {
  openCard();
  const button = await screen.findByRole("button", { name: "Turn on reminders" });
  expect(pwa.subscribeToPush).not.toHaveBeenCalled();
  expect(api.put).not.toHaveBeenCalled();

  userEvent.click(screen.getByLabelText("Reviews that are due"));
  userEvent.click(button);

  expect(await screen.findByRole("status")).toHaveTextContent("Reminders are on for this device.");
  expect(pwa.subscribeToPush).toHaveBeenCalledWith("server-key");
  expect(api.put).toHaveBeenCalledWith("/reminders/device", {
    endpoint,
    p256dh: "key",
    auth: "secret",
    timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    settings: { studyBlocks: true, reviews: false, exams: true, remindAt: "17:00" },
  });
  expect(screen.getByRole("button", { name: "Turn off" })).toBeInTheDocument();
});

test("shows the saved settings and saves changes without asking for permission again", async () => {
  openCard({ on: true });

  expect(await screen.findByLabelText("Remind me at")).toHaveValue("18:30");
  expect(screen.getByLabelText("Reviews that are due")).not.toBeChecked();

  userEvent.click(screen.getByLabelText("Reviews that are due"));
  userEvent.click(screen.getByRole("button", { name: "Save changes" }));

  expect(await screen.findByRole("status")).toHaveTextContent("Saved.");
  expect(api.put.mock.calls[0][1].settings).toEqual({ ...saved, reviews: true, remindAt: "18:30" });
  expect(pwa.subscribeToPush).not.toHaveBeenCalled();
});

test("turning reminders off removes the device", async () => {
  openCard({ on: true });

  userEvent.click(await screen.findByRole("button", { name: "Turn off" }));

  expect(await screen.findByRole("button", { name: "Turn on reminders" })).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/reminders/device/remove", { endpoint });
  expect(pwa.unsubscribeFromPush).toHaveBeenCalled();
});

test("explains when notifications are blocked", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  pwa.subscribeToPush.mockRejectedValue(new Error("Notifications are blocked."));
  openCard();

  userEvent.click(await screen.findByRole("button", { name: "Turn on reminders" }));

  expect(await screen.findByRole("alert")).toHaveTextContent("Notifications are blocked.");
  expect(api.put).not.toHaveBeenCalled();
});

test("leaves no subscription behind when the server refuses the device", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  openCard({ "PUT /reminders/device": httpError(400, { message: "Reminders do not support this browser yet." }) });

  userEvent.click(await screen.findByRole("button", { name: "Turn on reminders" }));

  expect(await screen.findByRole("alert")).toHaveTextContent("do not support this browser");
  expect(pwa.unsubscribeFromPush).toHaveBeenCalled();
  expect(screen.queryByRole("button", { name: "Turn off" })).not.toBeInTheDocument();
});

test("choosing nothing cannot be saved", async () => {
  openCard();
  const button = await screen.findByRole("button", { name: "Turn on reminders" });

  screen.getAllByRole("checkbox").forEach((box) => userEvent.click(box));

  expect(button).toBeDisabled();
});

test("says so when the server or the browser cannot do it", async () => {
  openCard({ "GET /reminders": { publicKey: null } });
  expect(await screen.findByText(/not available on this server/)).toBeInTheDocument();
  expect(screen.queryByRole("button")).not.toBeInTheDocument();

  pwa.isPushSupported.mockReturnValue(false);
  renderPage(<RemindersCard />);
  expect(screen.getByText(/This browser cannot show reminders/)).toBeInTheDocument();
});

test("offers to install the app only while the browser allows it", async () => {
  pwa.rememberInstallPrompt();
  renderPage(<InstallCard />);
  expect(screen.queryByRole("button")).not.toBeInTheDocument();

  const prompt = Object.assign(new Event("beforeinstallprompt"), { prompt: jest.fn().mockResolvedValue() });
  act(() => { window.dispatchEvent(prompt); });
  userEvent.click(screen.getByRole("button", { name: "Install" }));

  expect(prompt.prompt).toHaveBeenCalledTimes(1);
  await waitFor(() => expect(screen.queryByRole("button")).not.toBeInTheDocument());
});
