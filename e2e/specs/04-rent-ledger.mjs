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
  const mine = lines.filter((m) => m.to.includes(email) && /login code/.test(m.body));
  return mine.at(-1).body.match(/login code is: (\d{6})/)[1];
}
async function clickText(page, text, selector = "button, a") {
  await page.waitForFunction((t, s) => [...document.querySelectorAll(s)].some((el) => el.textContent.trim().includes(t) && !el.disabled),
    { timeout: 15000 }, text, selector);
  await page.evaluate((t, s) => {
    const el = [...document.querySelectorAll(s)].find((e) => e.textContent.trim().includes(t) && !e.disabled);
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
const textHas = (page, t, timeout = 15000) => page.waitForFunction((x) => document.body.innerText.includes(x), { timeout }, t);
const setValue = (page, sel, v) => page.$eval(sel, (el, v) => {
  const proto = el.tagName === "SELECT" ? HTMLSelectElement.prototype : HTMLInputElement.prototype;
  Object.getOwnPropertyDescriptor(proto, "value").set.call(el, v);
  el.dispatchEvent(new Event(el.tagName === "SELECT" ? "change" : "input", { bubbles: true }));
}, v);

const browser = await puppeteer.launch({ executablePath: E2E.chrome, args: ["--no-sandbox"], headless: true });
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
  a.on("console", (m) => { if (m.type() === "error" && !m.text().includes("401")) errors.push("asha console: " + m.text()); });
  await a.setViewport({ width: 1366, height: 900 });
  await a.goto(`${BASE}/login`);
  await login(a, asha, "Asha Rao");
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await clickText(a, "New tenancy");
  await a.waitForSelector("#property-nickname");
  await a.type("#property-nickname", "Indiranagar 2BHK");
  await a.type("#property-addressLine1", "14, 12th Main, HAL 2nd Stage");
  await a.type("#property-locality", "Indiranagar");
  await a.type("#property-city", "Bengaluru");
  await a.type("#property-pincode", "560038");
  await a.type("#terms-rent", "15000");
  await a.type("#terms-deposit", "45000");
  await setValue(a, "#terms-startDate", "2026-11-01");
  await setValue(a, "#terms-rentDueDay", "5").catch(() => {});
  await clickText(a, "1 RK", "button[role=radio]");
  await clickText(a, "Create tenancy");
  await a.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 15000 });
  const tenancyUrl = a.url();

  // Before activation, the Rent tab explains why it's empty.
  await a.goto(tenancyUrl + "/rent");
  await textHas(a, "Rent starts once the tenancy is active");
  await a.goto(tenancyUrl);
  await clickText(a, "Create invite link");
  await a.waitForSelector('input[aria-label="Invite link"]');
  const link = await a.$eval('input[aria-label="Invite link"]', (el) => el.value);

  const ctxB = await browser.createBrowserContext();
  const b = await ctxB.newPage();
  b.on("pageerror", (e) => errors.push("ravi: " + e.message));
  b.on("console", (m) => { if (m.type() === "error" && !m.text().includes("401")) errors.push("ravi console: " + m.text()); });
  await b.setViewport({ width: 390, height: 844, isMobile: true, hasTouch: true });
  await b.goto(link);
  await clickText(b, "Log in or sign up to join");
  await login(b, ravi, "Ravi Kumar");
  await textHas(b, "Join as landlord");
  await clickText(b, "Join as landlord");
  await textHas(b, "Review and confirm the details");
  await clickText(b, "Confirm version 1");
  await textHas(b, "Both sides confirmed these details");

  // ---- Asha sees what's owed and pays online ----
  await a.goto(tenancyUrl + "/rent");
  await textHas(a, "Pay rent online");
  await textHas(a, "Includes overdue charges");
  const due = await a.$eval('section[aria-label="Rent summary"]', (el) => el.innerText);
  if (!due.includes("₹75,000")) throw new Error("Due now should be ₹75,000:\n" + due);
  await a.screenshot({ path: `${shots}/m5-1-tenant-due.png`, fullPage: true });
  const suggested = await a.$eval("#pay-amount", (el) => el.value);
  if (suggested !== "75000") throw new Error("suggested amount " + suggested);
  await clickText(a, "Pay ₹75,000");
  await a.waitForSelector('[role="dialog"]');
  await a.screenshot({ path: `${shots}/m5-2-checkout.png` });
  // First a declined attempt, then a successful one.
  await clickText(a, "Simulate a declined payment");
  await textHas(a, "Payment declined by the simulated bank");
  await clickText(a, "Pay ₹75,000");
  await a.waitForSelector('[role="dialog"]');
  await a.evaluate(() => [...document.querySelectorAll('[role="dialog"] button')].find((b) => b.textContent.includes("Pay ₹75,000")).click());
  await textHas(a, "Payment of ₹75,000 received");
  await textHas(a, "All caught up");
  await clickText(a, "Download receipt (PDF)");
  for (let i = 0; i < 50 && !fs.readdirSync(download).some((f) => f.endsWith(".pdf")); i++) await sleep(200);
  const receipt = fs.readdirSync(download).find((f) => f.endsWith(".pdf"));
  if (!receipt) throw new Error("receipt not downloaded");

  // ---- Asha reports January's rent paid by UPI ----
  await clickText(a, "Report a payment");
  await a.type("#offline-amount", "15000");
  await a.type("#offline-ref", "UTR 4471");
  await clickText(a, "Report payment");
  await textHas(a, "It will count once your landlord confirms it");
  await textHas(a, "Awaiting landlord");
  await a.screenshot({ path: `${shots}/m5-3-tenant-paid.png`, fullPage: true });

  // ---- Ravi confirms on his phone, records and voids a cash payment ----
  await b.goto(tenancyUrl + "/rent");
  await textHas(b, "Record a payment");
  await clickText(b, "I received this");
  await textHas(b, "Confirmed");
  await clickText(b, "Record a payment", "button");
  await b.waitForSelector("#offline-amount");
  await b.type("#offline-amount", "1000");
  await setValue(b, "#offline-method", "CASH");
  await clickText(b, "Record payment", "button[type=submit]");
  await textHas(b, "Recorded ₹1,000");
  await clickText(b, "Void…");
  await b.waitForSelector('input[id^="reason-"]');
  await b.type('input[id^="reason-"]', "Entered by mistake");
  await clickText(b, "Void payment");
  await textHas(b, "Voided: Entered by mistake");
  await textHas(b, "Balanced");
  await b.screenshot({ path: `${shots}/m5-4-landlord-mobile.png`, fullPage: true });

  await a.reload();
  await a.waitForSelector('section[aria-label="Rent summary"]');
  const totals = await a.$eval('section[aria-label="Rent summary"]', (el) => el.innerText);
  if (!totals.includes("₹90,000")) throw new Error("Paid to date should be ₹90,000:\n" + totals);
  await a.screenshot({ path: `${shots}/m5-5-tenant-final.png`, fullPage: true });

  // The simulated webhook arrives after the browser callback; check it was applied once.
  await sleep(2500);
  const mail = fs.readFileSync(E2E.mailLog, "utf8");
  if (!/Receipt_RNT-\d+_=C2=B7_=E2=82=B975,000/.test(mail)) throw new Error("receipt email missing");
  if (!/Asha_Rao_says_they_paid_=E2=82=B915,000/.test(mail)) throw new Error("reported-payment email missing");
  console.log("E2E M5 OK", tenancyUrl, "receipt:", receipt);
} catch (e) {
  console.error("E2E M5 FAILED:", e.message);
  for (const [i, p] of (await browser.pages()).entries()) await p.screenshot({ path: `${shots}/m5-fail-${i}.png`, fullPage: true }).catch(() => {});
  process.exitCode = 1;
} finally {
  console.log("page errors:", errors.length ? errors.join("\n") : "none");
  await browser.close();
}
