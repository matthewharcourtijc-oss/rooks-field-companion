/* Rook's Field Companion — offline app shell.
   Bump CACHE_NAME whenever the shell or embedded manual changes. */
const CACHE_NAME = "harcom-field-companion-v0.9.23";
const APP_SHELL = ["./", "./index.html", "./field-readiness.js", "./field-records.js", "./field-records-ui.js", "./manifest.json", "./icon.svg", "./icon-192.png", "./icon-512.png", "./assets/harcom-logo.svg", "./assets/harcom-industries-logo.png", "./knowledge/crypto.js", "./knowledge/engine.js", "./knowledge/updater.js", "./knowledge/ui.js", "./knowledge/content/uk-core-v1.json", "./knowledge/illustrations/bleeding-pressure.svg", "./knowledge/illustrations/tree-identification.svg", "./knowledge/illustrations/foraging-checks.svg", "./knowledge/illustrations/tarp-a-frame.svg", "./knowledge/illustrations/camp-knots.svg", "./knowledge/illustrations/fire-safety.svg", "./knowledge/illustrations/water-treatment.svg"]
  .map(path => new URL(path, self.registration.scope).href);

self.addEventListener("install", event => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE_NAME);
    // Fail the install rather than activate a partially cached offline shell.
    await cache.addAll(APP_SHELL);
    // Do not force an update over open app windows. The browser activates this worker
    // after existing clients close, keeping the current session on its known-good shell.
  })());
});

self.addEventListener("activate", event => {
  event.waitUntil((async () => {
    const keys = await caches.keys();
    const previousCaches = keys.filter(key =>
      key.startsWith("harcom-field-companion-") && key !== CACHE_NAME
    );
    await Promise.all(previousCaches.map(key => caches.delete(key)));
    if (previousCaches.length === 0) await self.clients.claim();
    // During upgrades, the old worker has already waited for its clients to close.
  })());
});

self.addEventListener("fetch", event => {
  const request = event.request;
  if (request.method !== "GET") return;

  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;

  // Signed update manifests and versioned packages must be fetched fresh, never served from the app-shell cache.
  if (url.pathname.endsWith("/knowledge/release.json") || url.pathname.includes("/knowledge/releases/")) {
    event.respondWith(fetch(request, { cache: "no-store" }).catch(() => Response.error()));
    return;
  }

  if (request.mode === "navigate") {
    event.respondWith((async () => {
      try {
        const response = await fetch(request);
        if (response && response.ok) {
          const cache = await caches.open(CACHE_NAME);
          // Persist before resolving the fetch event so the write is not cut short.
          await cache.put(request, response.clone());
        }
        return response;
      } catch (error) {
        return (await caches.match(request))
          || (await caches.match(new URL("./index.html", self.registration.scope).href))
          || Response.error();
      }
    })());
    return;
  }

  event.respondWith((async () => {
    const cached = await caches.match(request);
    if (cached) return cached;

    try {
      const response = await fetch(request);
      if (response && response.ok) {
        const cache = await caches.open(CACHE_NAME);
        await cache.put(request, response.clone());
      }
      return response;
    } catch (error) {
      return Response.error();
    }
  })());
});
