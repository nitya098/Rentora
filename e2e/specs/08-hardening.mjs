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
const textHas = (page, t, timeout = 15000) => page.waitForFunction((x) => document.body.innerText.includes(x), { timeout }, t);
/** Logs in, skipping the name step for an account that already has one. */
async function loginAny(page, email, name) {
  await page.waitForSelector("#email", { timeout: 15000 });
  await page.type("#email", email);
  await clickText(page, "Email me a code");
  await page.waitForSelector('[aria-label="Digit 1 of 6"]');
  await sleep(500);
  await page.click('[aria-label="Digit 1 of 6"]');
  await page.keyboard.type(lastCode(email), { delay: 40 });
  await page.waitForFunction(() => document.querySelector("#displayName") || location.pathname === "/app", { timeout: 15000 });
  if (await page.$("#displayName")) {
    await page.type("#displayName", name);
    // Consent to the terms, asked once on the welcome step.
    if (await page.$('input[type="checkbox"]')) await page.click('input[type="checkbox"]');
    await clickText(page, "Continue");
  }
  await page.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
}
const run = Date.now();
const asha = `asha.${run}@example.com`;
const errors = [];
const cspViolations = [];

function watch(page, who) {
  page.on("pageerror", (e) => errors.push(`${who}: ${e.message}`));
  page.on("console", (m) => { if (/Content Security Policy|Refused to (load|connect|execute|frame)/i.test(m.text())) cspViolations.push(`${who}: ${m.text()}`); });
}
const photoCount = (page) => page.$eval('[aria-label="Inspection progress"]', (bar) => bar.parentElement.innerText);

try {
  // ---- Security headers on the web app ----
  const head = await fetch(`${BASE}/login`);
  const csp = head.headers.get("content-security-policy") ?? "";
  for (const directive of ["default-src 'self'", "frame-ancestors 'none'", "object-src 'none'"]) {
    if (!csp.includes(directive)) throw new Error(`CSP lacks ${directive}: ${csp}`);
  }
  if (!head.headers.get("strict-transport-security")) throw new Error("no HSTS header");
  // Metrics need their own token.
  const metrics = await fetch(`${E2E.apiUrl}/actuator/prometheus`);
  if (metrics.status !== 401) throw new Error(`metrics endpoint answered ${metrics.status} without a token`);
  const scraped = await fetch(`${E2E.apiUrl}/actuator/prometheus`, { headers: { Authorization: "Bearer e2e-metrics-token-0123456789abcdef0123" } });
  if (scraped.status !== 200 || !(await scraped.text()).includes("http_server_requests_seconds")) throw new Error("metrics scrape failed");
  console.log("headers and metrics: ok");

  // ---- Offline photo queue ----
  const ctxA = await browser.createBrowserContext();
  const a = await ctxA.newPage();
  watch(a, "asha");
  await a.setViewport({ width: 390, height: 844, isMobile: true, hasTouch: true });
  await a.goto(`${BASE}/login`);
  await login(a, asha, "Asha Rao");
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await clickText(a, "New tenancy");
  await a.waitForSelector("#property-nickname");
  await a.type("#property-nickname", "HSR 1RK");
  await a.type("#property-addressLine1", "7, 19th Main, Sector 2");
  await a.type("#property-city", "Bengaluru");
  await a.type("#property-pincode", "560102");
  await a.type("#terms-rent", "14000");
  await a.type("#terms-deposit", "42000");
  await a.$eval("#terms-startDate", (el) => {
    const set = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    set.call(el, "2027-03-01"); el.dispatchEvent(new Event("input", { bubbles: true }));
  });
  await clickText(a, "1 RK", "button[role=radio]");
  await clickText(a, "Create tenancy");
  await a.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 15000 });
  const tenancyUrl = a.url();
  await a.goto(tenancyUrl + "/inspection");
  await clickText(a, "Start move-in inspection");
  await a.waitForFunction(() => /0 of \d+ items checked/.test(document.body.innerText), { timeout: 15000 });

  // 1. No signal: two photos are kept on the phone.
  await a.setOfflineMode(true);
  await a.waitForFunction(() => document.body.innerText.includes("You're offline"), { timeout: 5000 });
  const input = await a.$("input[type=file]");
  await input.uploadFile(E2E.fixture("wall.jpg"));
  await a.waitForFunction(() => document.body.innerText.includes("Saved on this device"), { timeout: 15000 });
  await (await a.$("input[type=file]")).uploadFile(E2E.fixture("wall.jpg"));
  await a.waitForFunction(() => document.body.innerText.includes("2 photos so far"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m9-offline.png`, fullPage: false });
  if (!(await photoCount(a)).includes("0 photos")) throw new Error("nothing should have uploaded while offline");

  // 2. The phone reloads the page before signal returns, and the server is unreachable at first.
  await a.setRequestInterception(true);
  let blocked = 0;
  const block = (req) => {
    if (req.method() === "POST" && req.url().includes("/photos")) { blocked++; req.abort("internetdisconnected"); } else req.continue();
  };
  a.on("request", block);
  await a.setOfflineMode(false);
  await a.reload();
  await a.waitForFunction(() => document.body.innerText.includes("Uploading 2 photos"), { timeout: 15000 });
  for (let i = 0; i < 40 && blocked === 0; i++) await sleep(250);
  if (blocked === 0) throw new Error("expected the queue to try (and fail) after the reload");
  if (!(await photoCount(a)).includes("0 photos")) throw new Error("nothing should have reached the server yet");

  // 3. Signal returns: both upload, in order, and the banner goes away.
  a.off("request", block);
  await a.setRequestInterception(false);
  await a.evaluate(() => window.dispatchEvent(new Event("online")));
  await a.waitForFunction(() => document.querySelector('[aria-label="Inspection progress"]').parentElement.innerText.includes("2 photos"), { timeout: 30000 });
  await a.waitForFunction(() => !document.body.innerText.includes("Uploading"), { timeout: 15000 });
  const stored = await a.evaluate(() => new Promise((resolve) => {
    const r = indexedDB.open("rentora");
    r.onsuccess = () => { const q = r.result.transaction("photo-uploads").objectStore("photo-uploads").count(); q.onsuccess = () => resolve(q.result); };
  }));
  if (stored !== 0) throw new Error(`${stored} photos left in the device queue`);
  await a.screenshot({ path: `${shots}/m9-uploaded.png`, fullPage: false });
  console.log("offline queue: ok");

  // ---- Admin panel ----
  const ctxAdmin = await browser.createBrowserContext();
  const admin = await ctxAdmin.newPage();
  watch(admin, "admin");
  await admin.setViewport({ width: 1366, height: 900 });
  await admin.goto(`${BASE}/login`);
  await loginAny(admin, E2E.adminEmail, "Platform Admin");
  await admin.goto(`${BASE}/app/admin`);
  await textHas(admin, "Rentora at a glance");
  await textHas(admin, "Records by status");
  await admin.type("#admin-user-search", asha);
  await clickText(admin, "Search");
  await admin.waitForFunction((e) => document.querySelector("table[aria-label], table") && document.body.innerText.includes(e) && document.body.innerText.includes("1–1 of 1"), { timeout: 15000 }, asha);
  await admin.screenshot({ path: `${shots}/m9-admin.png`, fullPage: true });
  await clickText(admin, "Suspend", "td button");
  await admin.type('input[id^="reason-"]', "E2E check");
  await clickText(admin, "Suspend account");
  await textHas(admin, ": E2E check");
  // Asha's open session stops working.
  await a.reload();
  await a.waitForFunction(() => location.pathname === "/login", { timeout: 20000 });
  await clickText(admin, "Restore");
  await admin.waitForFunction(() => !document.body.innerText.includes(": E2E check") && document.body.innerText.includes("User suspended"), { timeout: 15000 });
  console.log("admin: ok");

  // A non-administrator sees nothing at /app/admin.
  await a.goto(`${BASE}/login`);
  await login(a, `other.${run}@example.com`, "Other User");
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await a.goto(`${BASE}/app/admin`);
  await textHas(a, "This page is for Rentora administrators.");

  if (cspViolations.length) throw new Error("CSP violations: " + cspViolations.join(" | "));
  if (errors.length) throw new Error("page errors: " + errors.join(" | "));
  console.log("E2E M9 OK");
} catch (e) {
  console.error("E2E FAILED", e.message, e.stack.split("\n").slice(1, 8).join(" ").replace(/file:[^)]*node_modules[^)]*/g, ""));
  try { const pages = await browser.pages(); for (const [i, p] of pages.entries()) await p.screenshot({ path: `${shots}/fail-m9-${i}.png`, fullPage: true }); } catch {}
  process.exitCode = 1;
} finally {
  await browser.close();
}
