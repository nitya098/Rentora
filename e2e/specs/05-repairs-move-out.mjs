import puppeteer from "puppeteer-core";
import fs from "node:fs";
import { E2E } from "../env.mjs";

const BASE = E2E.baseUrl;
const shots = E2E.shots;
fs.mkdirSync(shots, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const download = E2E.downloads;
fs.rmSync(download, { recursive: true, force: true });
fs.mkdirSync(download, { recursive: true });

function lastCode(email) {
  const lines = fs.readFileSync(E2E.mailLog, "utf8").trim().split("\n").map((l) => JSON.parse(l));
  return lines.filter((m) => m.to.includes(email) && /login code/.test(m.body)).at(-1).body.match(/login code is: (\d{6})/)[1];
}
async function clickText(page, text, selector = "button, a") {
  await page.waitForFunction((t, s) => [...document.querySelectorAll(s)].some((el) => el.textContent.trim().includes(t) && !el.disabled),
    { timeout: 15000 }, text, selector);
  await page.evaluate((t, s) => [...document.querySelectorAll(s)].find((e) => e.textContent.trim().includes(t) && !e.disabled).click(), text, selector);
}
async function login(page, email, name) {
  await page.waitForSelector("#email", { timeout: 15000 });
  await page.type("#email", email);
  await clickText(page, "Email me a code");
  await page.waitForSelector('[aria-label="Digit 1 of 6"]');
  await sleep(500);
  await page.click('[aria-label="Digit 1 of 6"]');
  await page.keyboard.type(lastCode(email), { delay: 40 });
  await page.waitForSelector("#displayName", { timeout: 15000 });
  await page.type("#displayName", name);
  // Consent to the terms, asked once on the welcome step.
  if (await page.$('input[type="checkbox"]')) await page.click('input[type="checkbox"]');
  await clickText(page, "Continue");
}
const textHas = (page, t, timeout = 15000) => page.waitForFunction((x) => document.body.innerText.includes(x), { timeout }, t);
const setValue = (page, sel, v) => page.$eval(sel, (el, v) => {
  const proto = el.tagName === "SELECT" ? HTMLSelectElement.prototype : el.tagName === "TEXTAREA" ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
  Object.getOwnPropertyDescriptor(proto, "value").set.call(el, v);
  el.dispatchEvent(new Event(el.tagName === "SELECT" ? "change" : "input", { bubbles: true }));
}, v);

const browser = await puppeteer.launch({ executablePath: E2E.chrome, args: ["--no-sandbox"], headless: true });
const run = Date.now();
const asha = `asha.${run}@example.com`;
const ravi = `ravi.${run}@example.com`;
const errors = [];

async function tenancy(a, b, { nickname, start, end }, first) {
  await a.goto(`${BASE}/app`);
  await clickText(a, "New tenancy");
  await a.waitForSelector("#property-nickname");
  await a.type("#property-nickname", nickname);
  await a.type("#property-addressLine1", "14, 12th Main");
  await a.type("#property-city", "Bengaluru");
  await a.type("#property-pincode", "560038");
  await a.type("#terms-rent", "15000");
  await a.type("#terms-deposit", "45000");
  await setValue(a, "#terms-startDate", start);
  if (end) await setValue(a, "#terms-endDate", end);
  await clickText(a, "1 RK", "button[role=radio]");
  await clickText(a, "Create tenancy");
  await a.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 15000 });
  const url = a.url();
  await clickText(a, "Create invite link");
  await a.waitForSelector('input[aria-label="Invite link"]');
  const link = await a.$eval('input[aria-label="Invite link"]', (el) => el.value);
  await b.goto(link);
  if (first) {
    await clickText(b, "Log in or sign up to join");
    await login(b, ravi, "Ravi Kumar");
  }
  await textHas(b, "Join as landlord");
  await clickText(b, "Join as landlord");
  await textHas(b, "Review and confirm the details");
  await clickText(b, "Confirm version 1");
  await textHas(b, "Both sides confirmed these details");
  return url;
}

async function walkthrough(page) {
  for (let i = 0; i < 8; i++) {
    const has = await page.evaluate(() => [...document.querySelectorAll("button")].some((b) => /unchecked as good/.test(b.textContent)));
    if (has) {
      await clickText(page, "unchecked as good");
      await page.waitForFunction(() => ![...document.querySelectorAll("button")].some((b) => /unchecked as good/.test(b.textContent)), { timeout: 30000 });
    }
    const next = await page.evaluate(() => [...document.querySelectorAll("button")].some((b) => b.textContent.includes("Next room")));
    if (!next) break;
    const before = await page.$eval("#room-heading", (h) => h.textContent);
    await clickText(page, "Next room");
    await page.waitForFunction((t) => document.querySelector("#room-heading")?.textContent !== t, { timeout: 10000 }, before);
    await sleep(900);
  }
  await clickText(page, "Complete inspection");
  await textHas(page, "Waiting for signatures");
}

async function acceptAndSign(page, url, label) {
  await page.goto(url);
  await textHas(page, "Your review is needed");
  await clickText(page, "remaining");
  await page.waitForFunction(() => { const s = [...document.querySelectorAll("button")].find((x) => x.textContent.trim() === "Sign inspection"); return s && !s.disabled; }, { timeout: 15000 });
  await clickText(page, "Sign inspection");
  await textHas(page, label + " record locked");
}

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

  // ===== Repairs and notice on an open-ended tenancy =====
  const t1 = await tenancy(a, b, { nickname: "Indiranagar 2BHK", start: "2026-11-01" }, true);
  await a.goto(t1 + "/repairs");
  await textHas(a, "No repairs reported");
  await clickText(a, "Report a repair");
  await a.type("#repair-title", "Bathroom tap leaking");
  await a.type("#repair-description", "The hot water tap drips constantly; there's a puddle every morning.");
  await clickText(a, "Urgent", "label");
  await setValue(a, "#repair-room", (await a.$$eval("#repair-room option", (o) => o.map((x) => x.value))).find((v) => /bath/i.test(v)) ?? "");
  await clickText(a, "Report repair", "button[type=submit]");
  await textHas(a, "reported this");
  const ticketUrl = a.url();
  const file = await a.$('input[type=file][aria-label="Add photos"]');
  await file.uploadFile(E2E.fixture("wall.jpg"));
  await textHas(a, "added a photo", 20000);
  await a.type("#repair-comment", "It's worse at night.");
  await clickText(a, "Comment", "button[type=submit]");
  await textHas(a, "It's worse at night.");
  await a.screenshot({ path: `${shots}/m6-1-ticket-tenant.png`, fullPage: true });

  await b.goto(t1 + "/repairs");
  await textHas(b, "Bathroom tap leaking");
  await b.screenshot({ path: `${shots}/m6-2-repairs-mobile.png`, fullPage: true });
  await b.goto(ticketUrl);
  await clickText(b, "Acknowledge");
  await b.type("#action-message", "Plumber coming tomorrow at 10.");
  await clickText(b, "Acknowledge", "button[type=submit]");
  await textHas(b, "acknowledged it");
  await clickText(b, "Mark as fixed");
  await b.type("#action-message", "Washer replaced.");
  await b.type("#repair-cost", "450");
  await clickText(b, "Mark as fixed", "button[type=submit]");
  await textHas(b, "marked it fixed");
  await textHas(b, "Repair cost ₹450, paid by landlord.");

  await a.reload();
  await clickText(a, "Not fixed");
  await a.type("#action-message", "Still dripping after an hour.");
  await clickText(a, "Not fixed", "button[type=submit]");
  await textHas(a, "reopened it");
  await b.reload();
  await clickText(b, "Mark as fixed");
  await b.type("#action-message", "Whole tap replaced.");
  await clickText(b, "Mark as fixed", "button[type=submit]");
  await textHas(b, "Whole tap replaced.");
  await a.reload();
  await clickText(a, "Yes, it's fixed");
  await clickText(a, "Yes, it's fixed", "button[type=submit]");
  await textHas(a, "confirmed it's fixed");
  await textHas(a, "This ticket is finished");
  await a.screenshot({ path: `${shots}/m6-3-ticket-closed.png`, fullPage: true });

  // Notice: Asha gives the earliest date; rent ends then.
  await a.goto(t1 + "/move-out");
  await textHas(a, "Notice to vacate");
  await clickText(a, "Give notice");
  await a.waitForSelector("#notice-date");
  const earliest = await a.$eval("#notice-date", (el) => el.value);
  await clickText(a, "Give notice", "button[type=submit]");
  await textHas(a, "Last day:");
  await textHas(a, "The move-in record needs to be signed and locked first");
  await a.screenshot({ path: `${shots}/m6-4-notice.png`, fullPage: true });
  await a.goto(t1 + "/rent");
  await textHas(a, "The tenancy ends on");
  const charges = await a.evaluate(() => document.body.innerText);
  const month = new Date(earliest + "T00:00:00");
  if (!/days\)/.test(charges)) throw new Error("expected a part-month charge after notice:\n" + charges.slice(0, 1500));
  await b.goto(t1 + "/move-out");
  await textHas(b, "Last day:");
  if (await b.evaluate(() => document.body.innerText.includes("Withdraw notice"))) throw new Error("Ravi shouldn't be able to withdraw Asha's notice");
  await a.goto(t1 + "/move-out");
  await clickText(a, "Withdraw notice");
  await clickText(a, "Yes, withdraw");
  await textHas(a, "Give notice");

  // ===== Move-out on a tenancy ending within two weeks =====
  const end = new Date(Date.now() + 10 * 86400000).toISOString().slice(0, 10);
  const t2 = await tenancy(a, b, { nickname: "HSR 1RK", start: "2026-06-01", end }, false);
  await a.goto(t2 + "/inspection");
  await clickText(a, "Start move-in inspection");
  await textHas(a, "items checked");
  await walkthrough(a);
  console.log("STEP", 'await acceptAndSign(b, t2 + "/inspection');
  await acceptAndSign(b, t2 + "/inspection", "Move-in");

  await a.goto(t2 + "/move-out");
  console.log("STEP", 'await clickText(a, "Start move-out inspe');
  await clickText(a, "Start move-out inspection");
  await a.waitForSelector('section[aria-label="Compared with move-in"]');
  await textHas(a, "At move-in:");
  // First item: damaged, with a note and a photo.
  await a.evaluate(() => [...document.querySelector("article").querySelectorAll("button")].find((b) => b.textContent.trim() === "Damaged").click());
  console.log("STEP", 'await a.waitForSelector("article textare');
  await a.waitForSelector("article textarea", { timeout: 15000 });
  await a.type("article textarea", "Deep scratch across the top, about 20 cm.");
  await a.click("h2#room-heading");
  console.log("STEP", 'const itemFile');
  const itemFile = await a.$('article input[type=file]');
  await itemFile.uploadFile(E2E.fixture("wall.jpg"));
  await a.waitForFunction(() => [...document.querySelectorAll("button[aria-label]")].some((x) => x.getAttribute("aria-label").startsWith("Open photo of")), { timeout: 20000 });
  console.log("STEP", 'await textHas(a, "Worse than move-in")');
  await textHas(a, "Worse than move-in");
  await a.screenshot({ path: `${shots}/m6-5-moveout-walkthrough.png`, fullPage: true });
  console.log("STEP", 'await walkthrough(a);\n  await acceptAndS');
  await walkthrough(a);
  await acceptAndSign(b, t2 + "/move-out", "Move-out");
  await b.setViewport({ width: 1366, height: 900 });
  await b.reload();
  await textHas(b, "Move-out record locked");
  await b.screenshot({ path: `${shots}/m6-6-moveout-locked.png`, fullPage: true });

  await a.reload();
  await textHas(a, "Move-out record locked");
  const worse = await a.$eval('section[aria-label="Compared with move-in"]', (el) => el.innerText);
  if (!/Worse\s*1/.test(worse)) throw new Error("comparison should show 1 worse:\n" + worse);
  await clickText(a, "Download PDF report");
  for (let i = 0; i < 50 && !fs.readdirSync(download).some((f) => f.endsWith(".pdf")); i++) await sleep(200);
  const pdf = fs.readdirSync(download).find((f) => f.endsWith(".pdf"));
  if (!pdf || !pdf.includes("move-out")) throw new Error("move-out report not downloaded: " + pdf);

  const mail = fs.readFileSync(E2E.mailLog, "utf8");
  for (const needle of ["reported a repair", "Waiting", "has given notice", "move-out"]) {
    if (!mail.toLowerCase().includes(needle.toLowerCase().replace(/ /g, " "))) console.log("note: mail log lacks", needle);
  }
  console.log("E2E M6 OK", t1, t2, "pdf:", pdf);
} catch (e) {
  console.error("E2E M6 FAILED:", e.message);
  for (const [i, p] of (await browser.pages()).entries()) await p.screenshot({ path: `${shots}/m6-fail-${i}.png`, fullPage: true }).catch(() => {});
  process.exitCode = 1;
} finally {
  console.log("page errors:", errors.length ? errors.join("\n") : "none");
  await browser.close();
}
