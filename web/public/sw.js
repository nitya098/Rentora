/*
 * Rentora service worker (ADR 0019).
 *
 * What it does:
 *   - Keeps the app's build files (/_next/static/*, which have content hashes in their names) and the icons, so the
 *     installed app starts quickly.
 *   - Keeps one page, /offline, with the files it needs, and shows it when a page can't be loaded offline.
 *
 * What it never does: store pages or API responses. Everything under /api (tenancies, photos, receipts, sessions)
 * and every HTML page goes straight to the network, so nothing about anyone's tenancy is ever written to the cache,
 * and signing out leaves nothing behind. Requests to other sites and anything but GET are not touched at all.
 */
const VERSION = "v1";
const STATIC_CACHE = `rentora-static-${VERSION}`;
const OFFLINE_CACHE = `rentora-offline-${VERSION}`;
const OFFLINE_URL = "/offline";
const MAX_STATIC_ENTRIES = 300;

self.addEventListener("install", (event) => {
  event.waitUntil(
    (async () => {
      const cache = await caches.open(OFFLINE_CACHE);
      const response = await fetch(OFFLINE_URL, { cache: "reload", credentials: "omit" });
      if (!response.ok) throw new Error(`offline page: HTTP ${response.status}`);
      const html = await response.clone().text();
      // The offline page's own scripts, styles and fonts, so it renders without a connection.
      // (Matched in the HTML and in the escaped RSC payload inside it, so stop at a backslash too.)
      const found = html.match(/\/_next\/static\/[^"'\s)\\<>]+/g) ?? [];
      const assets = [...new Set(found.map((u) => u.replaceAll("&amp;", "&")))];
      await cache.put(OFFLINE_URL, response);
      await cache.addAll(["/icons/icon-192.png", ...assets]);
      await self.skipWaiting();
    })(),
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    (async () => {
      const keep = new Set([STATIC_CACHE, OFFLINE_CACHE]);
      for (const name of await caches.keys()) if (name.startsWith("rentora-") && !keep.has(name)) await caches.delete(name);
      await self.clients.claim();
    })(),
  );
});

function isStatic(url) {
  return url.pathname.startsWith("/_next/static/") || url.pathname.startsWith("/icons/");
}

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith("/api/")) return; // never cached, never intercepted

  if (request.mode === "navigate") {
    event.respondWith(
      fetch(request).catch(async () => (await caches.match(OFFLINE_URL, { cacheName: OFFLINE_CACHE })) ?? Response.error()),
    );
    return;
  }

  if (isStatic(url)) event.respondWith(cacheFirst(event, request));
});

async function cacheFirst(event, request) {
  const cached = await caches.match(request);
  if (cached) return cached;
  const response = await fetch(request);
  if (response.ok && response.type === "basic") {
    const copy = response.clone();
    event.waitUntil(
      caches.open(STATIC_CACHE).then(async (cache) => {
        await cache.put(request, copy);
        const keys = await cache.keys();
        for (const old of keys.slice(0, Math.max(0, keys.length - MAX_STATIC_ENTRIES))) await cache.delete(old);
      }),
    );
  }
  return response;
}
