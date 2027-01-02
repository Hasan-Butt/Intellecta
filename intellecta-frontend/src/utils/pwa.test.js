import fs from "fs";
import path from "path";
import { getPushSubscription, isPushSupported, subscribeToPush } from "./pwa";

describe("push subscription", () => {
  const define = (target, name, value) => Object.defineProperty(target, name, { value, configurable: true });
  let pushManager;

  beforeEach(() => {
    pushManager = { getSubscription: jest.fn().mockResolvedValue(null), subscribe: jest.fn().mockResolvedValue("new") };
    const registration = { pushManager };
    define(navigator, "serviceWorker", {
      getRegistration: () => Promise.resolve(registration),
      ready: Promise.resolve(registration),
    });
    define(window, "PushManager", function PushManager() {});
    define(window, "Notification", { requestPermission: jest.fn().mockResolvedValue("granted") });
  });

  afterEach(() => {
    delete navigator.serviceWorker;
    delete window.PushManager;
    delete window.Notification;
  });

  test("replaces an old subscription and decodes the server's key", async () => {
    const old = { unsubscribe: jest.fn().mockResolvedValue(true) };
    pushManager.getSubscription.mockResolvedValue(old);

    await expect(subscribeToPush("-_8B")).resolves.toBe("new");

    expect(old.unsubscribe).toHaveBeenCalled();
    const { userVisibleOnly, applicationServerKey } = pushManager.subscribe.mock.calls[0][0];
    expect(userVisibleOnly).toBe(true);
    expect([...applicationServerKey]).toEqual([251, 255, 1]);
  });

  test("does not subscribe without permission", async () => {
    window.Notification.requestPermission.mockResolvedValue("denied");

    await expect(subscribeToPush("AAAA")).rejects.toThrow("Notifications are blocked");

    expect(pushManager.subscribe).not.toHaveBeenCalled();
  });

  test("a browser without push has no subscription", async () => {
    delete window.PushManager;

    expect(isPushSupported()).toBe(false);
    await expect(getPushSubscription()).resolves.toBeNull();
  });
});

describe("service worker", () => {
  const source = fs.readFileSync(path.join(__dirname, "../../public/service-worker.js"), "utf8");
  let handlers;
  let self;
  let caches;
  let fetch;

  beforeEach(() => {
    handlers = {};
    self = {
      location: { origin: "https://app.test" },
      addEventListener: (name, handler) => { handlers[name] = handler; },
      registration: { showNotification: jest.fn().mockResolvedValue() },
      clients: { matchAll: jest.fn().mockResolvedValue([]), openWindow: jest.fn().mockResolvedValue() },
    };
    caches = { match: jest.fn().mockResolvedValue("offline page") };
    fetch = jest.fn();
    // eslint-disable-next-line no-new-func -- runs the real file with stand-ins for the browser's globals
    new Function("self", "caches", "fetch", source)(self, caches, fetch);
  });

  const run = async (name, event) => {
    let work;
    handlers[name]({ waitUntil: (promise) => { work = promise; }, ...event });
    await work;
  };

  test("shows the reminder it receives", async () => {
    await run("push", { data: { json: () => ({ title: "Plan", body: "Physics 2h", link: "/schedule" }) } });

    expect(self.registration.showNotification).toHaveBeenCalledWith(
      "Plan",
      expect.objectContaining({ body: "Physics 2h", data: { link: "/schedule" } })
    );
  });

  test("still shows a notification when the message cannot be read", async () => {
    await run("push", { data: null });

    expect(self.registration.showNotification).toHaveBeenCalledWith("Intellecta", expect.anything());
  });

  test("a click opens the page without touching a window that shows something else", async () => {
    const focusSession = { url: "https://app.test/focus", focus: jest.fn() };
    self.clients.matchAll.mockResolvedValue([focusSession]);
    const notification = { close: jest.fn(), data: { link: "/schedule" } };

    await run("notificationclick", { notification });
    expect(notification.close).toHaveBeenCalled();
    expect(self.clients.openWindow).toHaveBeenCalledWith("https://app.test/schedule");
    expect(focusSession.focus).not.toHaveBeenCalled();

    const schedule = { url: "https://app.test/schedule", focus: jest.fn() };
    self.clients.matchAll.mockResolvedValue([focusSession, schedule]);
    await run("notificationclick", { notification });
    expect(schedule.focus).toHaveBeenCalled();
    expect(self.clients.openWindow).toHaveBeenCalledTimes(1);
  });

  test("shows the offline page only for page loads that fail", async () => {
    const respondWith = jest.fn();
    handlers.fetch({ request: { mode: "cors", url: "https://app.test/api" }, respondWith });
    expect(respondWith).not.toHaveBeenCalled();

    fetch.mockRejectedValueOnce(new Error("offline"));
    handlers.fetch({ request: { mode: "navigate" }, respondWith });
    await expect(respondWith.mock.calls[0][0]).resolves.toBe("offline page");

    fetch.mockResolvedValueOnce("the page");
    handlers.fetch({ request: { mode: "navigate" }, respondWith });
    await expect(respondWith.mock.calls[1][0]).resolves.toBe("the page");
  });

  test("keeps the offline page's theme script for when there is no connection", async () => {
    const cache = { addAll: jest.fn().mockResolvedValue() };
    caches.open = jest.fn().mockResolvedValue(cache);
    self.skipWaiting = jest.fn();
    await run("install", {});
    expect(cache.addAll).toHaveBeenCalledWith(["/offline.html", "/theme.js"]);

    const respondWith = jest.fn();
    fetch.mockRejectedValueOnce(new Error("offline"));
    caches.match.mockResolvedValueOnce("theme script");
    handlers.fetch({ request: { mode: "no-cors", url: "https://app.test/theme.js" }, respondWith });
    await expect(respondWith.mock.calls[0][0]).resolves.toBe("theme script");
  });
});
