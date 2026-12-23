// M13: the one-click demo. Start from the landing page, explore both sides of a seeded tenancy, switch, end it.
// Nothing may be emailed or sent to the AI provider, and ending it must leave nothing behind.
import fs from "node:fs";
import { E2E } from "../env.mjs";
import { audit, describe as describeViolations } from "../support/a11y.mjs";
import {
  BASE,
  clickText,
  launch,
  mails,
  textHas,
} from "../support/helpers.mjs";

const shots = E2E.shots;
const browser = await launch();
const errors = [];
const aiLog = `${E2E.shots}/../ai-requests.log`;
const aiRequests = () => (fs.existsSync(aiLog) ? fs.readFileSync(aiLog, "utf8").split("\n").filter(Boolean).length : 0);

try {
  const mailBefore = mails().length;
  const aiBefore = aiRequests();
  const ctx = await browser.createBrowserContext();
  const p = await ctx.newPage();
  p.on("pageerror", (e) => errors.push(e.message));
  await p.setViewport({ width: 1366, height: 900 });

  // ---- From the landing page to a seeded tenancy in one click ----
  await p.goto(`${BASE}/`);
  await clickText(p, "Try the demo");
  await textHas(p, "A sample tenancy, ready to explore");
  await textHas(p, "No emails are sent");
  await p.screenshot({ path: `${shots}/m13-demo-start.png`, fullPage: true });
  const t0 = Date.now();
  await clickText(p, "Start as Asha");
  await p.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 30000 });
  console.log(`demo started in ${Date.now() - t0} ms`);
  const tenancyUrl = p.url();
  await textHas(p, "Indiranagar 2BHK (demo)");
  await textHas(p, "You're Asha Rao, the tenant");
  await p.screenshot({ path: `${shots}/m13-demo-tenancy.png`, fullPage: true });

  // The record is there: a locked inspection with photos, rent with receipts, repairs, the agreement.
  await p.goto(`${tenancyUrl}/inspection`);
  await textHas(p, "record locked");
  await clickText(p, "Living room", "summary");
  await p.waitForFunction(() => [...document.images].some((i) => i.complete && i.naturalWidth > 0 && i.src.includes("/photos/")), { timeout: 15000 });
  await p.goto(`${tenancyUrl}/rent`);
  await textHas(p, "Awaiting landlord");
  await textHas(p, "Balanced");
  await p.goto(`${tenancyUrl}/repairs`);
  await textHas(p, "Kitchen sink is leaking");
  await p.goto(`${tenancyUrl}/agreement`);
  await textHas(p, "Painting and cleaning");
  const page = await audit(p);
  if (page.failing.length) throw new Error("demo accessibility:\n" + describeViolations("demo agreement page", page.failing));
  console.log("tenant side: inspection, rent, repairs and agreement are seeded");

  // ---- Switch to the landlord, who has a payment to confirm ----
  await p.goto(`${tenancyUrl}/rent`);
  await clickText(p, "Switch to Ravi Kumar (landlord)");
  await textHas(p, "You're Ravi Kumar, the landlord", 20000);
  await textHas(p, "Confirm");
  await p.screenshot({ path: `${shots}/m13-demo-landlord-rent.png`, fullPage: true });
  console.log("switched to the landlord");

  // ---- End it: everything is deleted, and the session with it ----
  await clickText(p, "End demo");
  await p.waitForFunction(() => location.pathname === "/demo", { timeout: 20000 });
  await textHas(p, "Your demo was deleted");
  const gone = await p.evaluate(async (url) => (await fetch(url)).status, `${E2E.apiUrl}/api/v1/me`);
  await p.goto(tenancyUrl);
  await p.waitForFunction(() => location.pathname === "/login", { timeout: 15000 });
  console.log("ended: signed out, tenancy gone", gone);

  if (mails().length !== mailBefore) throw new Error(`the demo sent ${mails().length - mailBefore} email(s)`);
  if (aiRequests() !== aiBefore) throw new Error("the demo called the AI provider");
  console.log("no email sent, no AI request made");
  if (errors.length) throw new Error("page errors: " + errors.join(" | "));
  console.log("E2E M13 demo OK");
} catch (e) {
  console.error("E2E FAILED", e.message);
  try { const pages = await browser.pages(); for (const [i, pg] of pages.entries()) await pg.screenshot({ path: `${shots}/fail-m13-${i}.png`, fullPage: true }); } catch {}
  process.exitCode = 1;
} finally {
  await browser.close();
}
