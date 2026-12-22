import puppeteer from "puppeteer-core";
import fs from "node:fs";
import { E2E } from "../env.mjs";

const BASE = E2E.baseUrl;
const shots = E2E.shots;
fs.mkdirSync(shots, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function lastCode(email) {
  const lines = fs.readFileSync(E2E.mailLog, "utf8").trim().split("\n").map((l) => JSON.parse(l));
  const mine = lines.filter((m) => m.to.includes(email) && /login code/.test(m.body));
  return mine.at(-1).body.match(/login code is: (\d{6})/)[1];
}

async function clickText(page, text, selector = "button, a") {
  await page.waitForFunction(
    (t, s) => [...document.querySelectorAll(s)].some((el) => el.textContent.trim().includes(t)),
    { timeout: 15000 }, text, selector);
  await page.evaluate((t, s) => {
    const el = [...document.querySelectorAll(s)].find((e) => e.textContent.trim().includes(t));
    el.click();
  }, text, selector);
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

const browser = await puppeteer.launch({ executablePath: E2E.chrome, args: ["--no-sandbox"], headless: true });
const run = Date.now();
const asha = `asha.${run}@example.com`;
const ravi = `ravi.${run}@example.com`;
const errors = [];


const download = E2E.downloads;
fs.mkdirSync(download, { recursive: true });
async function allowDownloads(context) {
  const cdp = await browser.target().createCDPSession();
  await cdp.send("Browser.setDownloadBehavior", { behavior: "allow", downloadPath: download, browserContextId: context.id });
}
const textHas = (page, t, timeout = 15000) => page.waitForFunction((x) => document.body.innerText.includes(x), { timeout }, t);

try {
  // ---- Asha sets up an active tenancy with Ravi ----
  const ctxA = await browser.createBrowserContext();
  const a = await ctxA.newPage();
  a.on("pageerror", (e) => errors.push("asha: " + e.message));
  a.on("requestfailed", (r) => { if (!r.url().includes("favicon")) errors.push("asha request failed: " + r.url()); });
  await a.setViewport({ width: 1366, height: 900 });
  await a.goto(`${BASE}/login`);
  await login(a, asha, "Asha Rao");
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await clickText(a, "New tenancy");
  await a.waitForSelector("#property-nickname");
  await a.type("#property-nickname", "HSR 1RK");
  await a.type("#property-addressLine1", "221, 27th Main, Sector 2");
  await a.type("#property-locality", "HSR Layout");
  await a.type("#property-city", "Bengaluru");
  await a.type("#property-pincode", "560102");
  await a.type("#terms-rent", "15000");
  await a.type("#terms-deposit", "45000");
  await a.$eval("#terms-startDate", (el) => {
    const set = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    set.call(el, "2027-03-01"); el.dispatchEvent(new Event("input", { bubbles: true }));
  });
  await clickText(a, "1 RK", "button[role=radio]");
  await clickText(a, "Create tenancy");
  await a.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 15000 });
  const tenancyUrl = a.url();
  await clickText(a, "Create invite link");
  await a.waitForSelector('input[aria-label="Invite link"]');
  const link = await a.$eval('input[aria-label="Invite link"]', (el) => el.value);

  const ctxB = await browser.createBrowserContext();
  const b = await ctxB.newPage();
  b.on("pageerror", (e) => errors.push("ravi: " + e.message));
  await b.setViewport({ width: 390, height: 844, isMobile: true, hasTouch: true });
  await b.goto(link);
  await textHas(b, "Log in or sign up to join");
  await clickText(b, "Log in or sign up to join");
  await login(b, ravi, "Ravi Kumar");
  await textHas(b, "Join as landlord");
  await clickText(b, "Join as landlord");
  await textHas(b, "Review and confirm the details");
  await clickText(b, "Confirm version 1");
  await textHas(b, "Both sides confirmed these details");

  // ---- Asha records and completes ----
  await a.goto(tenancyUrl + "/inspection");
  await textHas(a, "Record the flat as it is today");
  await clickText(a, "Start move-in inspection");
  await textHas(a, "items checked");
  const fileInput = await a.$('input[type=file]');
  await fileInput.uploadFile(E2E.fixture("wall.jpg"));
  await textHas(a, "1 photo", 20000);
  for (let i = 0; i < 6; i++) {
    const has = await a.evaluate(() => [...document.querySelectorAll("button")].some((b) => /unchecked as good/.test(b.textContent)));
    if (has) {
      await clickText(a, "unchecked as good");
      await a.waitForFunction(() => ![...document.querySelectorAll("button")].some((b) => /unchecked as good/.test(b.textContent)), { timeout: 30000 });
    }
    const next = await a.evaluate(() => [...document.querySelectorAll("button")].some((b) => b.textContent.includes("Next room")));
    if (!next) break;
    const before = await a.$eval("#room-heading", (h) => h.textContent);
    await clickText(a, "Next room");
    await a.waitForFunction((t) => document.querySelector("#room-heading")?.textContent !== t, { timeout: 10000 }, before);
    await sleep(200);
  }
  await clickText(a, "Complete inspection");
  await textHas(a, "Waiting for signatures");
  await a.screenshot({ path: `${shots}/m4-awaiting.png`, fullPage: true });

  // ---- Ravi reviews on his phone: one dispute with a photo, accept the rest, sign ----
  await b.goto(tenancyUrl + "/inspection");
  await textHas(b, "Your review is needed");
  await b.screenshot({ path: `${shots}/m4-review-mobile.png`, fullPage: false });
  await clickText(b, "Dispute");
  await b.waitForSelector('textarea[id^="dispute-"]');
  await b.type('textarea[id^="dispute-"]', "Only 2 keys were handed over, not 3.");
  const disputeFile = await b.$('form input[type=file]');
  await disputeFile.uploadFile(E2E.fixture("wall.jpg"));
  await b.waitForFunction(() => [...document.querySelectorAll("button[aria-label]")].some((x) => x.getAttribute("aria-label").startsWith("Open dispute photo")), { timeout: 20000 });
  await clickText(b, "Save dispute");
  await textHas(b, "1 disputed");
  await clickText(b, "remaining");
  await b.waitForFunction(() => { const s = [...document.querySelectorAll("button")].find((x) => x.textContent.trim() === "Sign inspection"); return s && !s.disabled; }, { timeout: 15000 });
  await b.screenshot({ path: `${shots}/m4-review-done-mobile.png`, fullPage: false });
  await clickText(b, "Sign inspection");
  await textHas(b, "Move-in record locked");

  // ---- Locked view: verify, amendment, PDF ----
  await b.setViewport({ width: 1366, height: 900 });
  await b.reload();
  await textHas(b, "Move-in record locked");
  await clickText(b, "Verify integrity");
  await textHas(b, "Intact");
  await b.type("#amend-text", "Third key returned by Asha on 2 March; counted at handover.");
  await clickText(b, "Add amendment");
  await textHas(b, "Third key returned");
  await b.screenshot({ path: `${shots}/m4-locked.png`, fullPage: true });

  await allowDownloads(ctxA);
  await a.reload();
  await textHas(a, "Move-in record locked");
  await clickText(a, "Download PDF report");
  for (let i = 0; i < 40 && !fs.readdirSync(download).some((f) => f.endsWith(".pdf")); i++) await sleep(250);
  console.log("downloads:", fs.readdirSync(download));
  console.log("E2E M4 OK", tenancyUrl);
} catch (e) {
  console.error("E2E FAILED", e.message);
  try { const pages = await browser.pages(); for (const [i, p] of pages.entries()) await p.screenshot({ path: `${shots}/fail-${i}.png`, fullPage: true }); } catch {}
  process.exitCode = 1;
} finally {
  console.log("page errors:", errors.length ? errors : "none");
  await browser.close();
}
