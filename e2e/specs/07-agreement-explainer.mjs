import fs from "node:fs";
import { E2E } from "../env.mjs";
import {
  BASE,
  clickText,
  createTenancy,
  launch,
  login,
  textHas,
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
const url = await createTenancy(a, b, { nickname: "Indiranagar 1RK", start: "2027-02-01", end: "2027-12-31" }, { email: ravi, name: "Ravi Kumar" });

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
await a.evaluate(() => [...document.querySelectorAll('button')].find((b) => b.closest("table") && b.textContent.startsWith("Show clause")).click());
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
