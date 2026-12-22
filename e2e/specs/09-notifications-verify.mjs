import puppeteer from "puppeteer-core";
import fs from "node:fs";
import path from "node:path";
import { E2E } from "../env.mjs";

const TERMS_VERSION = "2026-12";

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
const run = Date.now();
const errors = [];

/** Logs in through the API (the code still arrives by email, through the outbox). */
async function apiLogin(email, name) {
  const post = (path, body, token) => fetch(`${E2E.apiUrl}${path}`, { method: "POST",
    headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) }, body: JSON.stringify(body) });
  await post("/api/v1/auth/otp/request", { email });
  await sleep(300);
  const session = await (await post("/api/v1/auth/otp/verify", { email, code: lastCode(email) })).json();
  await fetch(`${E2E.apiUrl}/api/v1/me`, { method: "PATCH", headers: { "Content-Type": "application/json", Authorization: `Bearer ${session.accessToken}` },
    body: JSON.stringify({ displayName: name }) });
  await post("/api/v1/me/terms", { version: TERMS_VERSION }, session.accessToken);
  return session.accessToken;
}
async function api(method, path, token, body) {
  const res = await fetch(`${E2E.apiUrl}${path}`, { method, headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
    body: body === undefined ? undefined : JSON.stringify(body) });
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${await res.text()}`);
  return res.status === 204 ? null : res.json();
}

try {
  // ---- A tenancy where the landlord records a payment: the tenant gets an email and an in-app notification ----
  const ashaEmail = `asha.${run}@example.com`;
  const asha = await apiLogin(ashaEmail, "Asha Rao");
  const ravi = await apiLogin(`ravi.${run}@example.com`, "Ravi Kumar");
  const today = new Date(Date.now() + 5.5 * 3600_000).toISOString().slice(0, 10);
  const tenancy = await api("POST", "/api/v1/tenancies", asha, {
    myRole: "TENANT", layout: "BHK_1",
    property: { nickname: "Jayanagar 1BHK", addressLine1: "22, 9th Block", city: "Bengaluru", state: "Karnataka", pincode: "560069", propertyType: "APARTMENT" },
    terms: { monthlyRentPaise: 2_200_000, securityDepositPaise: 6_600_000, rentDueDay: 5, startDate: "2026-12-01", noticePeriodDays: 30 },
  });
  const invite = await api("POST", `/api/v1/tenancies/${tenancy.id}/invites`, asha, { role: "LANDLORD" });
  await api("POST", `/api/v1/invites/${invite.token}/accept`, ravi);
  await api("POST", `/api/v1/tenancies/${tenancy.id}/confirm`, ravi, { termsVersion: 1 });
  const overview = await api("POST", `/api/v1/tenancies/${tenancy.id}/rent/payments`, ravi, { amountPaise: 2_200_000, method: "UPI", paidOn: today });
  const payment = overview.payments.find((p) => p.receiptNumber);
  if (!payment) throw new Error("no receipted payment in " + JSON.stringify(overview.payments));
  console.log("payment recorded, receipt", payment.receiptNumber);

  // The receipt email reached the mail server through the outbox.
  // Wait for Asha's receipt specifically: earlier specs leave other receipts in the same mail log.
  const receiptsToAsha = () => fs.readFileSync(E2E.mailLog, "utf8").trim().split("\n").map((l) => JSON.parse(l))
    .filter((m) => m.to.includes(ashaEmail) && m.body.includes("Receipt"));
  for (let i = 0; i < 40 && receiptsToAsha().length === 0; i++) await sleep(250);
  const receiptMail = receiptsToAsha();
  if (receiptMail.length !== 1) throw new Error(`expected one receipt email to Asha, found ${receiptMail.length}`);
  // Login code emails are wiped from the outbox once sent (checked in the API tests); here, the code mail arrived.
  console.log("receipt email: delivered");

  // ---- The bell ----
  const ctx = await browser.createBrowserContext();
  const a = await ctx.newPage();
  a.on("pageerror", (e) => errors.push(e.message));
  await a.setViewport({ width: 1366, height: 900 });
  await a.goto(`${BASE}/login`);
  await a.waitForSelector("#email");
  await a.type("#email", ashaEmail);
  await clickText(a, "Email me a code");
  await a.waitForSelector('[aria-label="Digit 1 of 6"]');
  await sleep(800);
  await a.click('[aria-label="Digit 1 of 6"]');
  await a.keyboard.type(lastCode(ashaEmail), { delay: 40 });
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await a.waitForSelector('button[aria-label="Notifications, 1 unread"]', { timeout: 15000 });
  await a.click('button[aria-label="Notifications, 1 unread"]');
  await textHas(a, "Receipt ");
  await a.screenshot({ path: `${shots}/m10-bell.png` });
  await clickText(a, "Receipt ", "li button");
  await a.waitForFunction((id) => location.pathname === `/app/tenancies/${id}/rent`, { timeout: 15000 }, tenancy.id);
  await a.waitForSelector('button[aria-label="Notifications"]', { timeout: 15000 });
  console.log("bell: opened the rent page and cleared the count");

  // Email preferences on the profile.
  await a.goto(`${BASE}/app/profile`);
  await textHas(a, "Email notifications");
  await a.waitForSelector('button[role=switch][aria-labelledby="pref-RENT"][aria-checked="true"]');
  await a.click('button[role=switch][aria-labelledby="pref-RENT"]');
  await a.waitForSelector('button[role=switch][aria-labelledby="pref-RENT"][aria-checked="false"]');
  const prefs = await api("GET", "/api/v1/me/notification-preferences", asha);
  if (prefs.find((p) => p.category === "RENT").email !== false) throw new Error("preference not saved");
  if (!(await a.$('button[role=switch][aria-labelledby="pref-ACCOUNT"][disabled]'))) throw new Error("account emails should be locked on");
  await a.screenshot({ path: `${shots}/m10-preferences.png` });

  // ---- Verifying the receipt ----
  const res = await fetch(`${E2E.apiUrl}/api/v1/tenancies/${tenancy.id}/rent/payments/${payment.id}/receipt.pdf`, { headers: { Authorization: `Bearer ${asha}` } });
  const code = res.headers.get("x-rentora-document-code");
  const bytes = Buffer.from(await res.arrayBuffer());
  if (!code || code.length !== 12) throw new Error("no document code header");
  const genuine = path.join(E2E.downloads, "receipt.pdf");
  fs.writeFileSync(genuine, bytes);
  const forged = path.join(E2E.downloads, "receipt-edited.pdf");
  const edited = Buffer.from(bytes);
  edited[edited.length - 40] ^= 0x01;
  fs.writeFileSync(forged, edited);

  const v = await browser.newPage();
  v.on("pageerror", (e) => errors.push(e.message));
  await v.setViewport({ width: 390, height: 844, isMobile: true });
  await v.goto(`${BASE}/verify`);
  await textHas(v, "Is this Rentora document genuine?");
  await v.type("#code", `${code.slice(0, 4)}-${code.slice(4, 8)}-${code.slice(8)}`.toLowerCase());
  await clickText(v, "Look it up");
  await textHas(v, "Check your copy");
  await textHas(v, "Rent receipt");
  await textHas(v, "Bengaluru");
  const shown = await v.evaluate(() => document.body.innerText);
  if (shown.includes("Asha") || shown.includes("Jayanagar") || shown.includes("22,000")) throw new Error("verify page leaks details");
  await (await v.$("input[type=file]")).uploadFile(genuine);
  await textHas(v, "Genuine and unchanged");
  await v.screenshot({ path: `${shots}/m10-verify-genuine.png`, fullPage: true });
  await (await v.$("input[type=file]")).uploadFile(forged);
  await textHas(v, "This copy doesn't match");
  await v.screenshot({ path: `${shots}/m10-verify-forged.png`, fullPage: true });
  await v.goto(`${BASE}/verify/ZZZZ-ZZZZ-ZZZZ`);
  await textHas(v, "Not a Rentora document");
  console.log("verify: genuine accepted, edited copy refused, unknown code refused");

  if (errors.length) throw new Error("page errors: " + errors.join(" | "));
  console.log("E2E M10 OK");
} catch (e) {
  console.error("E2E FAILED", e.message);
  try { const pages = await browser.pages(); for (const [i, p] of pages.entries()) await p.screenshot({ path: `${shots}/fail-m10-${i}.png`, fullPage: true }); } catch {}
  process.exitCode = 1;
} finally {
  await browser.close();
}
