// M11: privacy notice and terms, consent (new and existing accounts), data export, account deletion,
// and photos stored without location metadata.
import puppeteer from "puppeteer-core";
import fs from "node:fs";
import path from "node:path";
import { E2E } from "../env.mjs";

const TERMS_VERSION = "2026-12";
const BASE = E2E.baseUrl;
const shots = E2E.shots;
const download = path.join(E2E.downloads, "m11");
fs.rmSync(download, { recursive: true, force: true });
fs.mkdirSync(download, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const mails = () => fs.readFileSync(E2E.mailLog, "utf8").trim().split("\n").map((l) => JSON.parse(l));

function lastCode(email) {
  const mine = mails().filter((m) => m.to.includes(email) && /login code/.test(m.body));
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

async function enterLoginCode(page, email) {
  await page.waitForSelector("#email", { timeout: 15000 });
  await page.type("#email", email);
  await clickText(page, "Email me a code");
  await page.waitForSelector('[aria-label="Digit 1 of 6"]');
  await sleep(500);
  await page.click('[aria-label="Digit 1 of 6"]');
  await page.keyboard.type(lastCode(email), { delay: 40 });
}

const post = (p, body, token) => fetch(`${E2E.apiUrl}${p}`, { method: "POST",
  headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) }, body: JSON.stringify(body ?? {}) });
async function apiLogin(email, name, { acceptTerms = true } = {}) {
  await post("/api/v1/auth/otp/request", { email });
  await sleep(300);
  const session = await (await post("/api/v1/auth/otp/verify", { email, code: lastCode(email) })).json();
  await fetch(`${E2E.apiUrl}/api/v1/me`, { method: "PATCH", headers: { "Content-Type": "application/json", Authorization: `Bearer ${session.accessToken}` },
    body: JSON.stringify({ displayName: name }) });
  if (acceptTerms) await post("/api/v1/me/terms", { version: TERMS_VERSION }, session.accessToken);
  return session.accessToken;
}

const browser = await puppeteer.launch({ executablePath: E2E.chrome, args: ["--no-sandbox"], headless: true });
const textHas = (page, t, timeout = 15000) => page.waitForFunction((x) => document.body.innerText.includes(x), { timeout }, t);
const run = Date.now();
const errors = [];

try {
  // ---- The notice and terms are public and linked from the landing page ----
  const ctx = await browser.createBrowserContext();
  const p = await ctx.newPage();
  p.on("pageerror", (e) => errors.push(e.message));
  await p.goto(`${BASE}/`);
  await clickText(p, "Privacy", "footer a");
  await textHas(p, "Your data in Rentora");
  await textHas(p, `Version ${TERMS_VERSION}`);
  await textHas(p, "Data Protection Board");
  await p.screenshot({ path: `${shots}/m11-privacy.png`, fullPage: true });
  await p.goto(`${BASE}/terms`);
  await textHas(p, "never holds your money");
  console.log("privacy notice and terms render");

  // ---- A new account must agree on the welcome step ----
  const nisha = `nisha.${run}@example.com`;
  await p.goto(`${BASE}/login`);
  await enterLoginCode(p, nisha);
  await p.waitForSelector("#displayName", { timeout: 15000 });
  await p.type("#displayName", "Nisha Iyer");
  await clickText(p, "Continue");
  await textHas(p, "Agree to the terms and privacy notice to continue.");
  await p.screenshot({ path: `${shots}/m11-welcome-consent.png`, fullPage: true });
  await p.click('input[type="checkbox"]');
  await clickText(p, "Continue");
  await p.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await post("/api/v1/auth/otp/request", { email: nisha });
  await sleep(300);
  const check = await (await post("/api/v1/auth/otp/verify", { email: nisha, code: lastCode(nisha) })).json();
  const me = await (await fetch(`${E2E.apiUrl}/api/v1/me`, { headers: { Authorization: `Bearer ${check.accessToken}` } })).json();
  if (!me.termsAccepted || me.termsVersion !== TERMS_VERSION) throw new Error("consent not recorded: " + JSON.stringify(me));
  console.log("new account: consent recorded with version", me.termsVersion);

  // ---- An existing account that never accepted sees the gate ----
  const omar = `omar.${run}@example.com`;
  await apiLogin(omar, "Omar Sheikh", { acceptTerms: false });
  const ctxO = await browser.createBrowserContext();
  const o = await ctxO.newPage();
  o.on("pageerror", (e) => errors.push("omar: " + e.message));
  await o.goto(`${BASE}/login`);
  await enterLoginCode(o, omar);
  await textHas(o, "Our terms and privacy notice");
  await o.screenshot({ path: `${shots}/m11-terms-gate.png`, fullPage: true });
  await clickText(o, "I agree");
  await o.waitForFunction(() => !document.body.innerText.includes("Our terms and privacy notice"), { timeout: 15000 });
  console.log("existing account: terms gate accepted");

  // ---- Photos are stored without location: upload one with EXIF GPS through the API ----
  const ravi = await apiLogin(`ravi.${run}@example.com`, "Ravi Kumar");
  const asha = await apiLogin(`asha.${run}@example.com`, "Asha Rao");
  const json = async (method, url, token, body) => {
    const r = await fetch(`${E2E.apiUrl}${url}`, { method, headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: body === undefined ? undefined : JSON.stringify(body) });
    if (!r.ok) throw new Error(`${method} ${url} -> ${r.status} ${await r.text()}`);
    return r.status === 204 || r.status === 202 ? null : r.json();
  };
  const tenancy = await json("POST", "/api/v1/tenancies", asha, {
    myRole: "TENANT", layout: "BHK_1",
    property: { nickname: "Indiranagar 1BHK", addressLine1: "5, 12th Main", city: "Bengaluru", state: "Karnataka", pincode: "560038", propertyType: "APARTMENT" },
    terms: { monthlyRentPaise: 2_000_000, securityDepositPaise: 6_000_000, rentDueDay: 5, startDate: "2026-12-01", noticePeriodDays: 30 },
  });
  const invite = await json("POST", `/api/v1/tenancies/${tenancy.id}/invites`, asha, { role: "LANDLORD" });
  await json("POST", `/api/v1/invites/${invite.token}/accept`, ravi);
  await json("POST", `/api/v1/tenancies/${tenancy.id}/confirm`, ravi, { termsVersion: 1 });
  const ticket = await json("POST", `/api/v1/tenancies/${tenancy.id}/repairs`, asha,
    { title: "Geyser not heating", description: "No hot water since Monday", category: "ELECTRICAL", urgency: "URGENT" });
  const photo = fs.readFileSync(E2E.fixture("gps-photo.jpg"));
  // The fixture carries EXIF with a GPS position (Bengaluru), the camera model and the time taken.
  if (!photo.includes(Buffer.from("Exif")) || !photo.includes(Buffer.from("Pixel 8"))) throw new Error("fixture has no EXIF");
  const form = new FormData();
  form.append("file", new Blob([photo], { type: "image/jpeg" }), "geyser.jpg");
  const up = await fetch(`${E2E.apiUrl}/api/v1/tenancies/${tenancy.id}/repairs/${ticket.summary.id}/photos`,
    { method: "POST", headers: { Authorization: `Bearer ${asha}` }, body: form });
  if (up.status !== 201) throw new Error("photo upload " + up.status + " " + (await up.text()));
  const detail = await up.json();
  const served = Buffer.from(await (await fetch(detail.events.at(-1).photos[0].url.startsWith("http")
    ? detail.events.at(-1).photos[0].url : `${E2E.apiUrl}${detail.events.at(-1).photos[0].url}`)).arrayBuffer());
  if (served.includes(Buffer.from("Exif")) || served.includes(Buffer.from("Pixel 8"))) throw new Error("served photo still has EXIF");
  if (served.length >= photo.length) throw new Error("photo was not stripped");
  console.log(`photo stored without metadata (${photo.length} -> ${served.length} bytes)`);

  // An active tenancy blocks deletion, with the reason.
  const blocked = await post("/api/v1/me/delete/request", {}, asha);
  if (blocked.status !== 409) throw new Error("deletion during an active tenancy: " + blocked.status);

  // ---- Nisha downloads her data and deletes her account from the profile ----
  const cdp = await browser.target().createCDPSession();
  await cdp.send("Browser.setDownloadBehavior", { behavior: "allow", downloadPath: download, browserContextId: ctx.id });
  await p.goto(`${BASE}/app/profile`);
  await textHas(p, "Your data");
  await clickText(p, "Download my data");
  let zip = null;
  for (let i = 0; i < 60 && !zip; i++) {
    await sleep(250);
    zip = fs.readdirSync(download).find((f) => f.startsWith("rentora-data-") && f.endsWith(".zip"));
  }
  if (!zip) throw new Error("export not downloaded: " + fs.readdirSync(download));
  const bytes = fs.readFileSync(path.join(download, zip));
  if (bytes.subarray(0, 2).toString() !== "PK" || !bytes.includes(Buffer.from("data.json"))) throw new Error("export is not a ZIP with data.json");
  console.log("export downloaded:", zip, bytes.length, "bytes");

  await clickText(p, "Delete my account…");
  await textHas(p, "Deleting can't be undone");
  await clickText(p, "Email me a code");
  await p.waitForSelector('[aria-label="Confirmation code"] input', { timeout: 15000 });
  let deleteMail = null;
  for (let i = 0; i < 40 && !deleteMail; i++) {
    await sleep(250);
    deleteMail = mails().filter((m) => m.to.includes(nisha) && /delete your Rentora account/.test(m.subject ?? m.body)).at(-1);
  }
  if (!deleteMail) throw new Error("no deletion code email");
  const code = deleteMail.body.match(/code is: (\d{6})/)[1];
  await p.screenshot({ path: `${shots}/m11-delete-code.png`, fullPage: true });
  await p.click('[aria-label="Digit 1 of 6"]');
  await p.keyboard.type(code, { delay: 40 });
  await p.waitForFunction(() => location.pathname === "/goodbye", { timeout: 15000 });
  await textHas(p, "Your account has been deleted");
  await sleep(1000); // the page signs out
  await p.screenshot({ path: `${shots}/m11-deleted.png`, fullPage: true });
  for (let i = 0; i < 40 && !mails().some((m) => m.to.includes(nisha) && /has been deleted/.test(m.subject ?? m.body)); i++) await sleep(250);
  if (!mails().some((m) => m.to.includes(nisha) && /has been deleted/.test(m.subject ?? m.body))) throw new Error("no deletion confirmation email");
  console.log("account deleted from the profile; confirmation emailed");

  // The app is signed out; signing in again with the same email starts a fresh account, asked for consent again.
  await p.goto(`${BASE}/app/profile`);
  await p.waitForFunction(() => location.pathname === "/login", { timeout: 15000 });
  await enterLoginCode(p, nisha);
  await p.waitForSelector("#displayName", { timeout: 15000 });
  if (!(await p.$('input[type="checkbox"]'))) throw new Error("new account after deletion should be asked for consent");
  console.log("same email starts a fresh account");

  if (errors.length) throw new Error("page errors: " + errors.join(" | "));
  console.log("E2E M11 OK");
} catch (e) {
  console.error("E2E FAILED", e.message);
  try { const pages = await browser.pages(); for (const [i, pg] of pages.entries()) await pg.screenshot({ path: `${shots}/fail-m11-${i}.png`, fullPage: true }); } catch {}
  process.exitCode = 1;
} finally {
  await browser.close();
}
