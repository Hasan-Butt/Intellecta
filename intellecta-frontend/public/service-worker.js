// Shows reminders, and a friendly page when there is no connection. The app itself is never
// cached here, so students always get the latest version.
const CACHE = "intellecta-offline-v2";
const OFFLINE_PAGE = "/offline.html";
const THEME_SCRIPT = "/theme.js"; // used by the offline page

self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll([OFFLINE_PAGE, THEME_SCRIPT])));
  self.skipWaiting();
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((names) =>
        Promise.all(
          names.filter((name) => name.startsWith("intellecta-offline-") && name !== CACHE).map((name) => caches.delete(name))
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  if (event.request.mode === "navigate") {
    event.respondWith(fetch(event.request).catch(() => caches.match(OFFLINE_PAGE)));
  } else if (new URL(event.request.url).pathname === THEME_SCRIPT) {
    event.respondWith(fetch(event.request).catch(() => caches.match(THEME_SCRIPT)));
  }
});

self.addEventListener("push", (event) => {
  // Browsers require a visible notification for every push, even one that cannot be read.
  let reminder = {};
  try {
    reminder = event.data.json();
  } catch (e) {
    // Keep the defaults below.
  }
  event.waitUntil(
    self.registration.showNotification(reminder.title || "Intellecta", {
      body: reminder.body || "Open Intellecta to see your plan for today.",
      icon: "/favicon-192x192.png",
      tag: "daily-reminder",
      data: { link: reminder.link || "/" },
    })
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const url = new URL(event.notification.data.link, self.location.origin).href;
  event.waitUntil(
    self.clients.matchAll({ type: "window" }).then((windows) => {
      // Never navigate an open window away: a focus session could be running in it.
      const open = windows.find((client) => client.url === url);
      return open ? open.focus() : self.clients.openWindow(url);
    })
  );
});
