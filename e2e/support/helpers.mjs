// Shared steps for the browser tests: email codes from the mail catcher, signing in through the UI or the API,
// clicking by visible text, and the tenancy and inspection flows several specs need.
import fs from "node:fs";
import puppeteer from "puppeteer-core";
import { E2E } from "../env.mjs";

export const BASE = E2E.baseUrl;
export const API = E2E.apiUrl;
/** The terms version the web app shows; must match Terms.CURRENT_VERSION in the API. */
export const TERMS_VERSION = "2026-12";

export const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// ---- Email (the catcher writes one JSON object per message) ----

export function mails() {
  if (!fs.existsSync(E2E.mailLog)) return [];
  return fs.readFileSync(E2E.mailLog, "utf8").trim().split("\n").filter(Boolean).map((l) => JSON.parse(l));
}

/** How many login codes have reached this email so far (pass to nextCode). */
export const codeCount = (email) => codeMails(email).length;

const codeMails = (email) => mails().filter((m) => m.to.includes(email) && /login code/.test(m.body));

export function lastCode(email) {
  return codeMails(email).at(-1).body.match(/login code is: (\d{6})/)[1];
}

/**
 * Waits for a login code sent after `seen` codes had already arrived for this email, and returns it. Email goes
 * out through the outbox after the request commits, so it can take a moment on a busy machine.
 */
export async function nextCode(email, seen, timeout = 10_000) {
  for (const end = Date.now() + timeout; Date.now() < end; await sleep(100)) {
    const all = codeMails(email);
    if (all.length > seen) return all.at(-1).body.match(/login code is: (\d{6})/)[1];
  }
  throw new Error(`no new login code for ${email} within ${timeout} ms`);
}

/** Waits up to `timeout` ms for an email matching `match`, and returns the newest one. */
export async function waitForMail(match, timeout = 10_000) {
  for (const end = Date.now() + timeout; Date.now() < end; await sleep(250)) {
    const found = mails().filter(match).at(-1);
    if (found) return found;
  }
  throw new Error("no matching email within " + timeout + " ms");
}

// ---- Pages ----

export function launch() {
  fs.mkdirSync(E2E.shots, { recursive: true });
  return puppeteer.launch({ executablePath: E2E.chrome, args: ["--no-sandbox"], headless: true });
}

/** Clicks the first enabled element matching `selector` whose text contains `text`, once there is one. */
export async function clickText(page, text, selector = "button, a") {
  await page.waitForFunction(
    (t, s) => [...document.querySelectorAll(s)].some((el) => el.textContent.trim().includes(t) && !el.disabled),
    { timeout: 15000 }, text, selector);
  await page.evaluate(
    (t, s) => [...document.querySelectorAll(s)].find((e) => e.textContent.trim().includes(t) && !e.disabled).click(),
    text, selector);
}

/**
 * Photos in the app load lazily, and headless Chrome doesn't always run the visibility checks that trigger that.
 * Waits for the page's photo elements, loads them now, and resolves once one has decoded.
 */
export async function loadPhotos(page, timeout = 15000) {
  await page.waitForFunction(() => [...document.images].some((i) => i.src.includes("/photos/")), { timeout });
  await page.evaluate(async () => {
    const photos = [...document.images].filter((i) => i.src.includes("/photos/"));
    for (const img of photos) img.loading = "eager";
    await Promise.any(photos.map((img) => img.decode()));
  });
}

export const textHas = (page, text, timeout = 15000) =>
  page.waitForFunction((x) => document.body.innerText.includes(x), { timeout }, text);

/** Sets a controlled input, select or textarea the way React expects (date inputs can't be typed into). */
export const setValue = (page, selector, value) =>
  page.$eval(selector, (el, v) => {
    const proto = el.tagName === "SELECT" ? HTMLSelectElement.prototype
      : el.tagName === "TEXTAREA" ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    Object.getOwnPropertyDescriptor(proto, "value").set.call(el, v);
    el.dispatchEvent(new Event(el.tagName === "SELECT" ? "change" : "input", { bubbles: true }));
  }, value);

/** Lets a browser context download into `dir`. */
export async function allowDownloads(browser, context, dir) {
  const cdp = await browser.target().createCDPSession();
  await cdp.send("Browser.setDownloadBehavior", { behavior: "allow", downloadPath: dir, browserContextId: context.id });
}

// ---- Signing in ----

/** From the login page: enter the email, then the code that arrives. */
export async function enterLoginCode(page, email) {
  await page.waitForSelector("#email", { timeout: 15000 });
  await page.type("#email", email);
  const seen = codeMails(email).length;
  await clickText(page, "Email me a code");
  await page.waitForSelector('[aria-label="Digit 1 of 6"]');
  const code = await nextCode(email, seen);
  await page.click('[aria-label="Digit 1 of 6"]');
  await page.keyboard.type(code, { delay: 40 });
}

/** Signs up a new account through the UI: code, name, consent to the terms. */
export async function login(page, email, name) {
  await enterLoginCode(page, email);
  await page.waitForSelector("#displayName", { timeout: 15000 });
  await page.type("#displayName", name);
  // Consent to the terms, asked once on the welcome step.
  if (await page.$('input[type="checkbox"]')) await page.click('input[type="checkbox"]');
  await clickText(page, "Continue");
}

/** Logs in through the UI, skipping the welcome step for an account that already has a name. */
export async function loginAny(page, email, name) {
  await enterLoginCode(page, email);
  await page.waitForFunction(() => document.querySelector("#displayName") || location.pathname === "/app", { timeout: 15000 });
  if (await page.$("#displayName")) {
    await page.type("#displayName", name);
    if (await page.$('input[type="checkbox"]')) await page.click('input[type="checkbox"]');
    await clickText(page, "Continue");
  }
  await page.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
}

// ---- The API directly ----

export const post = (path, body, token) => fetch(`${API}${path}`, {
  method: "POST",
  headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
  body: JSON.stringify(body ?? {}),
});

/** Calls the API and returns the JSON body (null for 202/204); throws on an error status. */
export async function api(method, path, token, body) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${await res.text()}`);
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

/** Signs in through the API (the code still arrives by email, through the outbox) and returns the access token. */
export async function apiLogin(email, name, { acceptTerms = true } = {}) {
  const seen = codeMails(email).length;
  await post("/api/v1/auth/otp/request", { email });
  const session = await (await post("/api/v1/auth/otp/verify", { email, code: await nextCode(email, seen) })).json();
  await fetch(`${API}/api/v1/me`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${session.accessToken}` },
    body: JSON.stringify({ displayName: name }),
  });
  if (acceptTerms) await post("/api/v1/me/terms", { version: TERMS_VERSION }, session.accessToken);
  return session.accessToken;
}

// ---- Flows ----

/**
 * The tenant on `a` creates a 1 RK tenancy and an invite link; the landlord on `b` joins and confirms. Pass
 * `signUp` ({ email, name }) the first time, when `b` still needs an account. Returns the tenancy's URL.
 */
export async function createTenancy(a, b, { nickname, start, end }, signUp) {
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
  if (signUp) {
    await clickText(b, "Log in or sign up to join");
    await login(b, signUp.email, signUp.name);
  }
  await textHas(b, "Join as landlord");
  await clickText(b, "Join as landlord");
  await textHas(b, "Review and confirm the details");
  await clickText(b, "Confirm version 1");
  await textHas(b, "Both sides confirmed these details");
  return url;
}

/** On an open inspection page: marks every room's unchecked items good, room by room, then completes it. */
export async function walkthrough(page) {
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

/** The other party accepts every item and signs; `label` is "Move-in" or "Move-out". */
export async function acceptAndSign(page, url, label) {
  await page.goto(url);
  await textHas(page, "Your review is needed");
  await clickText(page, "remaining");
  await page.waitForFunction(() => {
    const s = [...document.querySelectorAll("button")].find((x) => x.textContent.trim() === "Sign inspection");
    return s && !s.disabled;
  }, { timeout: 15000 });
  await clickText(page, "Sign inspection");
  await textHas(page, label + " record locked");
}
