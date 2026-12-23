// M13: Rentora installs as a PWA. The manifest and icons are valid, the service worker registers, a page that can't
// load offline shows the offline page, and after using the app nothing from the API or any page is in the cache.
import { E2E } from "../env.mjs";
import { BASE, clickText, launch, textHas } from "../support/helpers.mjs";

const shots = E2E.shots;
const browser = await launch();
const errors = [];

try {
  const ctx = await browser.createBrowserContext();
  const p = await ctx.newPage();
  p.on("pageerror", (e) => errors.push(e.message));
  await p.setViewport({ width: 412, height: 860, isMobile: true, hasTouch: true });

  // ---- Manifest and icons ----
  await p.goto(`${BASE}/`);
  const manifestHref = await p.$eval('link[rel="manifest"]', (l) => l.getAttribute("href"));
  const manifest = await p.evaluate(async (href) => (await fetch(href)).json(), manifestHref);
  for (const key of ["name", "short_name", "start_url", "display", "icons"]) if (!manifest[key]) throw new Error(`manifest has no ${key}`);
  if (manifest.display !== "standalone") throw new Error("manifest display isn't standalone");
  const sizes = manifest.icons.map((i) => `${i.sizes}/${i.purpose}`);
  for (const need of ["192x192/any", "512x512/any", "512x512/maskable"]) if (!sizes.includes(need)) throw new Error(`no ${need} icon`);
  for (const icon of manifest.icons) {
    const size = await p.evaluate(async (src) => {
      const img = new Image();
      img.src = src;
      await img.decode();
      return `${img.naturalWidth}x${img.naturalHeight}`;
    }, icon.src);
    if (size !== icon.sizes) throw new Error(`${icon.src} is ${size}, manifest says ${icon.sizes}`);
  }
  const apple = await p.$eval('link[rel="apple-touch-icon"]', (l) => l.href);
  if (!(await p.evaluate(async (u) => (await fetch(u)).ok, apple))) throw new Error("apple touch icon missing");
  console.log(`manifest OK: ${manifest.icons.length} icons, start_url ${manifest.start_url}`);

  // ---- Service worker ----
  const scope = await p.evaluate(async () => (await navigator.serviceWorker.ready).scope);
  if (scope !== `${BASE}/`) throw new Error(`service worker scope ${scope}`);
  await p.reload(); // now controlled by the worker
  if (!(await p.evaluate(() => !!navigator.serviceWorker.controller))) throw new Error("page isn't controlled by the service worker");
  console.log("service worker registered and controlling the page");

  // ---- Use the app with real API data (a demo sandbox), then look in the caches ----
  await p.goto(`${BASE}/demo`);
  await clickText(p, "Start as Asha");
  await p.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 30000 });
  const tenancyUrl = p.url();
  for (const tab of ["inspection", "rent", "repairs", "agreement"]) {
    await p.goto(`${tenancyUrl}/${tab}`);
    await textHas(p, "Indiranagar 2BHK (demo)");
  }
  await p.goto(`${tenancyUrl}/inspection`);
  await clickText(p, "Living room", "summary");
  // Photos load lazily: bring the first into view.
  await p.waitForFunction(() => [...document.images].some((i) => i.src.includes("/photos/")), { timeout: 15000 });
  await p.evaluate(() => [...document.images].find((i) => i.src.includes("/photos/")).scrollIntoView());
  await p.waitForFunction(() => [...document.images].some((i) => i.complete && i.naturalWidth > 0 && i.src.includes("/photos/")), { timeout: 15000 });
  const cached = await p.evaluate(async () => {
    const out = [];
    for (const name of await caches.keys()) for (const req of await (await caches.open(name)).keys()) out.push(new URL(req.url).pathname);
    return out;
  });
  const leaks = cached.filter((u) => !(u.startsWith("/_next/static/") || u.startsWith("/icons/") || u === "/offline"));
  if (leaks.length) throw new Error("cached more than static files: " + leaks.join(", "));
  if (!cached.includes("/offline")) throw new Error("offline page isn't cached");
  console.log(`caches hold ${cached.length} entries, all static files or /offline; no API responses, photos or pages`);

  // ---- Offline: a page that can't load shows the offline page ----
  // Take both the page and the service worker offline (the worker does its own fetching).
  const swTarget = await browser.waitForTarget((t) => t.type() === "service_worker" && t.url().startsWith(BASE));
  const sw = await swTarget.createCDPSession();
  await sw.send("Network.enable");
  const network = (offline) => sw.send("Network.emulateNetworkConditions", { offline, latency: 0, downloadThroughput: -1, uploadThroughput: -1 });
  await network(true);
  await p.setOfflineMode(true);
  await p.goto(`${tenancyUrl}/rent`).catch(() => undefined);
  await textHas(p, "You're offline");
  const styled = await p.$eval("h1", (h) => getComputedStyle(h).fontFamily);
  if (!/Fraunces/i.test(styled)) throw new Error("offline page rendered without its styles: " + styled);
  await p.screenshot({ path: `${shots}/m13-offline.png` });
  console.log("offline: the offline page is shown, styled");
  await network(false);
  await p.setOfflineMode(false);
  await p.waitForFunction(() => location.pathname.endsWith("/rent") && document.body.innerText.includes("Indiranagar"), { timeout: 20000 });
  console.log("back online: the page reloads by itself");

  await p.evaluate(async () => fetch("/api/v1/demo", { method: "DELETE" }));
  if (errors.length) throw new Error("page errors: " + errors.join(" | "));
  console.log("E2E M13 PWA OK");
} catch (e) {
  console.error("E2E FAILED", e.message);
  try { const pages = await browser.pages(); for (const [i, pg] of pages.entries()) await pg.screenshot({ path: `${shots}/fail-m13-pwa-${i}.png`, fullPage: true }); } catch {}
  process.exitCode = 1;
} finally {
  await browser.close();
}
