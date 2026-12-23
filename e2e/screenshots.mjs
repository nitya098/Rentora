// Takes the screenshots in docs/screenshots from a demo sandbox, so they show only fictional data.
// Run against the e2e stack (support/start-stack.sh): node screenshots.mjs
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { BASE, clickText, launch, textHas } from "./support/helpers.mjs";

const out = path.join(path.dirname(fileURLToPath(import.meta.url)), "..", "docs", "screenshots");
fs.mkdirSync(out, { recursive: true });
const browser = await launch();

async function shot(page, name) {
  await page.evaluate(() => document.fonts.ready);
  await new Promise((r) => setTimeout(r, 400));
  await page.screenshot({ path: path.join(out, `${name}.png`) });
  console.log("saved", name);
}

async function waitForPhotos(page) {
  await page.waitForFunction(() => [...document.images].filter((i) => i.src.includes("/photos/")).length > 0, { timeout: 15000 });
  await page.evaluate(async () => {
    for (const img of [...document.images].filter((i) => i.src.includes("/photos/"))) {
      img.loading = "eager";
      await img.decode().catch(() => undefined);
    }
  });
}

try {
  const ctx = await browser.createBrowserContext();
  const p = await ctx.newPage();
  await p.setViewport({ width: 1280, height: 800, deviceScaleFactor: 1.5 });

  await p.goto(`${BASE}/`);
  await shot(p, "landing");

  await p.goto(`${BASE}/demo`);
  await textHas(p, "A sample tenancy");
  await clickText(p, "Start as Asha");
  await p.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 30000 });
  const tenancy = p.url();
  await textHas(p, "Indiranagar 2BHK (demo)");
  await shot(p, "tenancy-overview");

  await p.goto(`${tenancy}/inspection`);
  await textHas(p, "record locked");
  await clickText(p, "Living room", "summary");
  await waitForPhotos(p);
  await p.evaluate(() => {
    const room = [...document.querySelectorAll("summary")].find((s) => s.textContent.includes("Living room"));
    window.scrollTo(0, room.getBoundingClientRect().top + window.scrollY - 24);
  });
  await shot(p, "move-in-record");

  await p.goto(`${tenancy}/rent`);
  await textHas(p, "Balanced");
  await p.evaluate(() => window.scrollTo(0, 260));
  await shot(p, "rent-ledger");

  await p.goto(`${tenancy}/agreement`);
  await textHas(p, "Painting and cleaning");
  await p.evaluate(() => window.scrollTo(0, 260));
  await shot(p, "agreement-explainer");

  await p.goto(`${tenancy}/repairs`);
  await textHas(p, "Kitchen sink is leaking");
  await clickText(p, "Kitchen sink is leaking");
  await textHas(p, "Acknowledged");
  await waitForPhotos(p);
  await shot(p, "repair-ticket");

  // Phone: the landlord's view of the move-in record.
  await p.setViewport({ width: 390, height: 844, deviceScaleFactor: 2, isMobile: true, hasTouch: true });
  await p.goto(`${tenancy}/rent`);
  await clickText(p, "Switch to Ravi Kumar (landlord)");
  await textHas(p, "You're Ravi Kumar, the landlord", 20000);
  await shot(p, "phone-landlord-rent");

  await clickText(p, "End demo");
  await p.waitForFunction(() => location.pathname === "/demo", { timeout: 20000 });
  console.log("demo ended");
} finally {
  await browser.close();
}
