import fs from "node:fs";
import { E2E } from "../env.mjs";
import {
  BASE,
  acceptAndSign,
  clickText,
  createTenancy,
  launch,
  login,
  setValue,
  sleep,
  textHas,
  walkthrough,
} from "../support/helpers.mjs";

const shots = E2E.shots;
fs.mkdirSync(shots, { recursive: true });
const download = E2E.downloads;
fs.rmSync(download, { recursive: true, force: true });
fs.mkdirSync(download, { recursive: true });

const browser = await launch();
const run = Date.now();
const asha = `asha.${run}@example.com`;
const ravi = `ravi.${run}@example.com`;
const errors = [];

try {
  const ctxA = await browser.createBrowserContext();
  const cdp = await browser.target().createCDPSession();
  await cdp.send("Browser.setDownloadBehavior", { behavior: "allow", downloadPath: download, browserContextId: ctxA.id });
  const a = await ctxA.newPage();
  a.on("pageerror", (e) => errors.push("asha: " + e.message));
  await a.setViewport({ width: 1366, height: 900 });
  await a.goto(`${BASE}/login`);
  await login(a, asha, "Asha Rao");
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  const ctxB = await browser.createBrowserContext();
  const b = await ctxB.newPage();
  b.on("pageerror", (e) => errors.push("ravi: " + e.message));
  await b.setViewport({ width: 390, height: 844, isMobile: true, hasTouch: true });

  // A tenancy that ended a couple of days ago.
  const t = await createTenancy(a, b, { nickname: "Jayanagar 1BHK", start: "2026-09-01", end: "2026-12-20" }, { email: ravi, name: "Ravi Kumar" });

  // Ravi records everything paid (deposit and rent), straight from the Rent tab.
  await b.goto(t + "/rent");
  await b.waitForSelector('section[aria-label="Rent summary"]');
  const due = await b.$eval('section[aria-label="Rent summary"]', (el) => el.querySelector("p.font-serif").textContent);
  await clickText(b, "Record a payment", "button");
  await b.waitForSelector("#offline-amount");
  await b.type("#offline-amount", due.replace(/[^0-9.]/g, ""));
  await setValue(b, "#offline-method", "BANK_TRANSFER");
  await clickText(b, "Record payment", "button[type=submit]");
  await textHas(b, "A receipt has been issued");

  // Move-in, then move-out with one damaged item.
  await a.goto(t + "/inspection");
  await clickText(a, "Start move-in inspection");
  await textHas(a, "items checked");
  await walkthrough(a);
  await acceptAndSign(b, t + "/inspection", "Move-in");
  await a.goto(t + "/move-out");
  await clickText(a, "Start move-out inspection");
  await a.waitForSelector('section[aria-label="Compared with move-in"]');
  await a.evaluate(() => [...document.querySelector("article").querySelectorAll("button")].find((x) => x.textContent.trim() === "Damaged").click());
  await a.waitForSelector("article textarea", { timeout: 15000 });
  await a.type("article textarea", "Lock broken, door won't latch.");
  await a.click("h2#room-heading");
  await textHas(a, "Worse than move-in");
  await a.waitForFunction(() => document.body.innerText.includes("recorded by Asha Rao"), { timeout: 15000 });
  await sleep(1000);
  await walkthrough(a);
  await acceptAndSign(b, t + "/move-out", "Move-out");

  // ---- Settlement ----
  await b.setViewport({ width: 1366, height: 900 });
  await b.goto(t + "/settlement");
  await clickText(b, "Start the deposit settlement");
  await textHas(b, "Worse than at move-in");
  await clickText(b, "Use", "button");
  await b.type("#claim-amount", "3000");
  await clickText(b, "Add deduction", "button[type=submit]");
  await textHas(b, "Linked to a move-out item", 3000).catch(() => {});
  await b.waitForFunction(() => document.body.innerText.includes("Awaiting tenants") || document.body.innerText.includes("Send 1 deduction"), { timeout: 15000 });
  await b.screenshot({ path: `${shots}/m7-1-draft.png`, fullPage: true });

  await a.goto(t + "/settlement");
  await textHas(a, "preparing the deposit settlement");
  await clickText(b, "Send 1 deduction");
  await textHas(b, "Tenants have until");

  await a.reload();
  await textHas(a, "Please accept or dispute");
  await clickText(a, "Dispute");
  await a.type('textarea[id^="reason-"]', "The lock was already stiff at move-in.");
  await a.type('input[id^="amount-"]', "1500");
  await clickText(a, "Send dispute");
  await textHas(a, "Disputed");
  await a.screenshot({ path: `${shots}/m7-2-tenant-dispute.png`, fullPage: true });

  await b.reload();
  await textHas(b, "Would accept ₹1,500");
  await clickText(b, "Lower the amount");
  await clickText(b, "Lower amount", "button[type=submit]");
  await textHas(b, "Record refund of");
  await clickText(b, "Record refund of", "button[type=submit]");
  await textHas(b, "Waiting for the tenants to confirm");

  await a.reload();
  await textHas(a, "Has it reached you?");
  await clickText(a, "Yes, I received it");
  await textHas(a, "The deposit is settled and the tenancy has ended");
  await a.waitForFunction(() => [...document.querySelectorAll("span")].some((s) => s.textContent.trim() === "Ended"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m7-3-settled.png`, fullPage: true });
  await clickText(a, "Download statement (PDF)");
  for (let i = 0; i < 50 && !fs.readdirSync(download).some((f) => f.endsWith(".pdf")); i++) await sleep(200);
  const pdf = fs.readdirSync(download).find((f) => f.endsWith(".pdf"));
  if (!pdf || !pdf.includes("deposit-settlement")) throw new Error("statement not downloaded: " + pdf);
  await a.goto(t + "/rent");
  await textHas(a, "This tenancy has ended");
  await textHas(a, "Balanced");
  console.log("E2E M7 OK", t, "pdf:", pdf);
} catch (e) {
  console.error("E2E M7 FAILED:", e.message);
  for (const [i, p] of (await browser.pages()).entries()) await p.screenshot({ path: `${shots}/m7-fail-${i}.png`, fullPage: true }).catch(() => {});
  process.exitCode = 1;
} finally {
  console.log("page errors:", errors.length ? errors.join("\n") : "none");
  await browser.close();
}
