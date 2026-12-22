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
  a.on("console", (m) => { if (m.type() === "error") errors.push("asha console: " + m.text()); });
  await a.setViewport({ width: 1366, height: 900 });
  await a.goto(`${BASE}/login`);
  await login(a, asha, "Asha Rao");
  await a.waitForFunction(() => location.pathname === "/app", { timeout: 15000 });
  await clickText(a, "New tenancy");
  await a.waitForSelector("#property-nickname");
  await a.type("#property-nickname", "Koramangala 1BHK");
  await a.type("#property-addressLine1", "12, 4th Cross, 5th Block");
  await a.type("#property-city", "Bengaluru");
  await a.type("#property-pincode", "560034");
  await a.type("#terms-rent", "18000");
  await a.type("#terms-deposit", "54000");
  await a.$eval("#terms-startDate", (el) => {
    const set = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    set.call(el, "2027-02-01"); el.dispatchEvent(new Event("input", { bubbles: true }));
  });
  await clickText(a, "1 BHK", "button[role=radio]");
  await clickText(a, "Create tenancy");
  await a.waitForFunction(() => /\/app\/tenancies\/[0-9a-f-]{36}$/.test(location.pathname), { timeout: 15000 });
  const tenancyUrl = a.url();

  await clickText(a, "Move-in", "nav a, a");
  await a.waitForFunction(() => document.body.innerText.includes("Record the flat as it is today"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m3-start.png`, fullPage: true });
  await clickText(a, "Start move-in inspection");
  await a.waitForFunction(() => document.body.innerText.includes("of 38 items checked"), { timeout: 15000 });

  // First room: record two items, add a photo to the first.
  const radios = await a.$$('[role=radiogroup] button[role=radio]');
  await radios[0].click(); // Good on first item
  await a.waitForFunction(() => document.body.innerText.includes("1 of 38 items checked"), { timeout: 10000 });
  const fileInput = await a.$('input[type=file]');
  await fileInput.uploadFile(E2E.fixture("wall.jpg"));
  await a.waitForFunction(() => document.body.innerText.includes("1 photo"), { timeout: 20000 });
  await a.waitForFunction(() => [...document.querySelectorAll("article img")].some((img) => img.src.includes("/api/v1/photos/")), { timeout: 20000 });
  const src = await a.$eval('article img[src*="/api/v1/photos/"]', (img) => img.src);
  console.log("photo url:", src.replace(/signature=[^&]+/, "signature=…"));
  const photoResp = await a.evaluate(async (u) => { const r = await fetch(u); return { status: r.status, type: r.headers.get("content-type"), size: (await r.blob()).size }; }, src);
  console.log("photo served:", JSON.stringify(photoResp));

  // Mark the second item damaged without a note, then try to complete.
  const groups = await a.$$('[role=radiogroup]');
  const secondButtons = await groups[1].$$('button');
  await secondButtons[2].click(); // Damaged
  await a.waitForFunction(() => document.body.innerText.includes("A short note is needed"), { timeout: 10000 });
  const note = await a.$('textarea[placeholder*="required"]');
  await note.type("Lock sticks; key turns only halfway");
  await a.click("h2#room-heading");
  await a.waitForFunction(() => !document.body.innerText.includes("A short note is needed"), { timeout: 10000 });
  await a.screenshot({ path: `${shots}/m3-room-desktop.png`, fullPage: true });

  await clickText(a, "Complete inspection");
  await a.waitForFunction(() => document.body.innerText.includes("items still need a condition"), { timeout: 10000 });

  // Walk the remaining rooms using "Mark N unchecked as good".
  for (let i = 0; i < 6; i++) {
    const has = await a.evaluate(() => [...document.querySelectorAll("button")].some((b) => /unchecked as good/.test(b.textContent)));
    if (has) {
      await clickText(a, "unchecked as good");
      await a.waitForFunction(() => ![...document.querySelectorAll("button")].some((b) => /unchecked as good/.test(b.textContent) && !b.disabled && !b.getAttribute("aria-busy")), { timeout: 30000 });
    }
    const next = await a.evaluate(() => [...document.querySelectorAll("button")].some((b) => b.textContent.includes("Next room")));
    if (!next) break;
    const before = await a.$eval("#room-heading", (h) => h.textContent);
    await clickText(a, "Next room");
    await a.waitForFunction((t) => document.querySelector("#room-heading")?.textContent !== t, { timeout: 10000 }, before);
    await sleep(900);
  }
  await a.waitForFunction(() => document.body.innerText.includes("38 of 38 items checked"), { timeout: 15000 });
  await clickText(a, "Complete inspection");
  await a.waitForFunction(() => document.body.innerText.includes("Waiting for signatures"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m3-completed.png`, fullPage: true });
  await a.evaluate(() => document.querySelector("details").open = true);
  await a.evaluate(() => { const b = [...document.querySelectorAll("button[aria-label]")].find((x) => x.getAttribute("aria-label").includes("Open photo")); b.click(); });
  await a.waitForSelector('[role=dialog]');
  await sleep(500);
  await a.screenshot({ path: `${shots}/m3-photo-viewer.png` });
  await clickText(a, "Close");

  // Mobile view of an in-progress inspection
  await clickText(a, "Reopen inspection");
  await clickText(a, "Yes, reopen");
  await a.waitForFunction(() => document.body.innerText.includes("Complete inspection"), { timeout: 15000 });
  await a.setViewport({ width: 390, height: 844, isMobile: true, hasTouch: true });
  await a.goto(tenancyUrl + "/inspection");
  await a.waitForFunction(() => document.body.innerText.includes("items checked"), { timeout: 15000 });
  await a.screenshot({ path: `${shots}/m3-mobile.png`, fullPage: false });
  const overflow = await a.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
  console.log("mobile horizontal overflow px:", overflow);
  console.log("E2E M3 OK", tenancyUrl);
} catch (e) {
  console.error("E2E FAILED", e.message, e.stack.split("\n").slice(1,8).join(" ").replace(/file:[^)]*node_modules[^)]*/g, ""));
  try { const pages = await browser.pages(); for (const [i,p] of pages.entries()) await p.screenshot({ path: `${shots}/fail-${i}.png`, fullPage: true }); } catch {}
  process.exitCode = 1;
} finally {
  console.log("page errors:", errors.length ? errors : "none");
  await browser.close();
}
