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

try {
  const ctxA = await browser.createBrowserContext();
  const a = await ctxA.newPage();
  a.on("pageerror", (e) => errors.push("asha: " + e.message));
  await a.setViewport({ width: 1366, height: 900 });
  await a.goto(`${BASE}/login`);
  await login(a, asha, "Asha Rao");
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await a.waitForFunction(() => document.body.innerText.includes("Start your first tenancy"));
  await a.screenshot({ path: `${shots}/m2-home-empty.png`, fullPage: true });

  await clickText(a, "New tenancy");
  await a.waitForSelector("#property-nickname");
  await a.type("#property-nickname", "Indiranagar 2BHK");
  await a.type("#property-addressLine1", "Flat 302, Lake View Apartments");
  await a.type("#property-addressLine2", "12th Main Road");
  await a.type("#property-locality", "Indiranagar");
  await a.type("#property-city", "Bengaluru");
  await a.type("#property-pincode", "560038");
  await a.type("#terms-rent", "25000");
  await a.type("#terms-deposit", "100000");
  await a.$eval("#terms-startDate", (el) => {
    const set = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    set.call(el, "2027-01-01"); el.dispatchEvent(new Event("input", { bubbles: true }));
  });
  await a.screenshot({ path: `${shots}/m2-new-tenancy.png`, fullPage: true });
  await clickText(a, "Create tenancy");
  await a.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 15000 });
  await a.waitForFunction(() => document.body.innerText.includes("Invite someone"));
  const tenancyUrl = a.url();
  await a.screenshot({ path: `${shots}/m2-overview-draft.png`, fullPage: true });

  await clickText(a, "Create invite link");
  await a.waitForSelector('input[aria-label="Invite link"]');
  const link = await a.$eval('input[aria-label="Invite link"]', (el) => el.value);
  await a.screenshot({ path: `${shots}/m2-invite-ready.png`, fullPage: true });

  await clickText(a, "Rooms (");
  await a.waitForFunction(() => document.body.innerText.includes("Inspection checklist"));
  const newItem = await a.$('input[aria-label="New item"]');
  await newItem.type("Split AC");
  await clickText(a, "Add", "form button");
  await a.waitForFunction(() => document.body.innerText.includes("Split AC"));
  await a.screenshot({ path: `${shots}/m2-rooms.png`, fullPage: true });

  // Ravi opens the link signed out
  const ctxB = await browser.createBrowserContext();
  const b = await ctxB.newPage();
  b.on("pageerror", (e) => errors.push("ravi: " + e.message));
  await b.setViewport({ width: 390, height: 844, isMobile: true });
  await b.goto(link);
  await b.waitForFunction(() => document.body.innerText.includes("Log in or sign up to join"), { timeout: 15000 });
  await b.screenshot({ path: `${shots}/m2-invite-preview-mobile.png`, fullPage: true });
  await clickText(b, "Log in or sign up to join");
  await login(b, ravi, "Ravi Kumar");
  await b.waitForFunction(() => document.body.innerText.includes("Join as landlord"), { timeout: 15000 });
  await clickText(b, "Join as landlord");
  await b.waitForFunction(() => document.body.innerText.includes("Review and confirm the details"), { timeout: 15000 });
  await b.screenshot({ path: `${shots}/m2-ravi-review-mobile.png`, fullPage: true });
  await clickText(b, "Confirm version 1");
  await b.waitForFunction(() => document.body.innerText.includes("Both sides confirmed these details"), { timeout: 15000 });

  await a.goto(tenancyUrl);
  await a.waitForFunction(() => document.body.innerText.includes("Both sides confirmed"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m2-overview-active.png`, fullPage: true });
  await clickText(a, "Activity");
  await a.waitForFunction(() => document.body.innerText.includes("now active"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m2-activity.png`, fullPage: true });

  // Session survives a reload (refresh cookie) and logout works
  await a.goto(`${BASE}/app`);
  await a.waitForFunction(() => document.body.innerText.includes("Indiranagar 2BHK"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m2-home-list.png`, fullPage: true });
  await a.click('button[aria-haspopup="menu"]');
  await clickText(a, "Log out");
  await a.waitForFunction(() => location.pathname === "/login", { timeout: 15000 });
  await a.goto(`${BASE}/app`);
  await a.waitForFunction(() => location.pathname === "/login", { timeout: 15000 });
  console.log("E2E OK", tenancyUrl);
} catch (e) {
  console.error("E2E FAILED", e.message);
  process.exitCode = 1;
} finally {
  console.log("page errors:", errors.length ? errors : "none");
  await browser.close();
}
