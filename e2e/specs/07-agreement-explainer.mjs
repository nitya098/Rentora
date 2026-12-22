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


const ctxA = await browser.createBrowserContext();
const ctxB = await browser.createBrowserContext();
const a = await ctxA.newPage();
const b = await ctxB.newPage();
for (const p of [a, b]) {
  await p.setViewport({ width: 1366, height: 900 });
  p.on("pageerror", (e) => errors.push("pageerror: " + e.message));
  // Signed-out pages try a refresh first (401 expected); anything else failing is an error.
  p.on("response", (r) => { if (r.status() >= 400 && !r.url().endsWith("/auth/refresh")) errors.push(`${r.status()} ${r.request().method()} ${r.url()}`); });
}
await a.goto(`${BASE}/login`);
await login(a, asha, "Asha Rao");
await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
const url = await tenancy(a, b, { nickname: "Indiranagar 1RK", start: "2027-02-01", end: "2027-12-31" }, true);

// Asha adds the agreement.
await a.goto(url + "/agreement");
await textHas(a, "Know what you signed");
await textHas(a, "sent to Fake Gemini with ID numbers, phone numbers and email addresses removed");
await a.screenshot({ path: `${shots}/m8-01-empty.png` });
const input = await a.$('input[type=file]');
await input.uploadFile(E2E.fixture("agreement.pdf"));
await textHas(a, "Explain this agreement");
await textHas(a, "agreement.pdf");
await a.screenshot({ path: `${shots}/m8-02-uploaded.png` });
await clickText(a, "Explain it");
await textHas(a, "In short", 60000);
await textHas(a, "One term differs from Rentora");
await textHas(a, "Read by fake-gemini-1, checked against the text");
await a.screenshot({ path: `${shots}/m8-03-explained.png`, fullPage: true });

// The comparison: deposit differs, the rest match.
const rows = await a.$$eval("table tbody tr", (trs) => trs.map((t) => t.innerText.replace(/\s+/g, " ").trim()));
console.log("comparison:", rows);
if (!rows.some((r) => r.startsWith("Security deposit") && r.includes("₹60,000") && r.includes("₹45,000") && r.includes("Differs"))) throw new Error("deposit should differ");
for (const t of ["Monthly rent", "Rent due by", "Start date", "Duration", "Notice period"]) {
  if (!rows.some((r) => r.startsWith(t) && r.includes("Matches"))) throw new Error(t + " should match: " + rows.join(" | "));
}
// The AI's invented 8% isn't shown; the 5% in the text is.
const terms = await a.$eval("dl", (d) => d.innerText);
if (!terms.includes("5%") || terms.includes("8%")) throw new Error("escalation should be the verified 5%: " + terms);
// Citations open the clause.
await a.evaluate(() => [...document.querySelectorAll('button[aria-label^="Show clause"]')].find((b) => b.closest("table")).click());
await a.waitForSelector('li[aria-current="true"]');
const focusedClause = await a.$eval('li[aria-current="true"]', (li) => li.innerText);
console.log("focused clause:", focusedClause.slice(0, 80));
if (!/Rs\. 15,000/.test(focusedClause)) throw new Error("first comparison chip should open the rent clause");

// A question.
await a.type("#agreement-question", "Can I leave before the 11 months are up?");
await clickText(a, "Ask");
await textHas(a, "after giving one month's notice", 30000);
await a.screenshot({ path: `${shots}/m8-04-question.png`, fullPage: true });

// Ravi sees the same explanation, not Asha's question.
await b.goto(url + "/agreement");
await textHas(b, "In short");
await textHas(b, "added by Asha Rao");
const sees = await b.evaluate(() => document.body.innerText.includes("Can I leave before the 11 months"));
if (sees) throw new Error("questions should be private");
// Mobile layout.
await b.setViewport({ width: 390, height: 844, isMobile: true });
await b.reload();
await textHas(b, "In short");
await b.screenshot({ path: `${shots}/m8-05-mobile.png`, fullPage: true });
await clickText(b, "Show 10 clauses").catch(async () => clickText(b, "clauses"));
await b.screenshot({ path: `${shots}/m8-06-mobile-clauses.png` });

const sent = fs.readFileSync(E2E.aiLog, "utf8");
if (sent.includes("98450 12345")) throw new Error("phone number reached the AI");
if (!sent.includes("[PHONE]")) throw new Error("expected redaction marker");
console.log("AI requests:", sent.trim().split("\n").length);
console.log("errors:", errors);
await browser.close();
if (errors.length) process.exit(1);
console.log("M8 E2E PASSED");
