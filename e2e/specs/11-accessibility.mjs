// M12: accessibility. Every main page, signed out and signed in, at desktop and phone widths, audited with
// axe-core (WCAG 2.2 A/AA and best practices). Serious or critical findings fail; others are listed. Also
// checks keyboard basics: a skip link that works, visible focus, and dialogs that keep and return focus.
import fs from "node:fs";
import { E2E } from "../env.mjs";
import { audit, describe } from "../support/a11y.mjs";
import {
  BASE,
  api,
  apiLogin,
  codeCount,
  launch,
  loginAny,
  nextCode,
  sleep,
  textHas,
} from "../support/helpers.mjs";

const shots = E2E.shots;
const run = Date.now();
const browser = await launch();
const report = [];
const failures = [];
const errors = [];

async function check(page, name, options) {
  await sleep(400); // let client components settle
  const { violations, failing } = await audit(page, options);
  if (violations.length) report.push(describe(name, violations));
  if (failing.length) failures.push(describe(name, failing));
  console.log(`${failing.length ? "FAIL" : "ok  "} ${name}${violations.length ? ` (${violations.length} finding${violations.length > 1 ? "s" : ""})` : ""}`);
}

async function visit(page, path, name, waitText, options) {
  await page.goto(`${BASE}${path}`, { waitUntil: "networkidle0" });
  // Case-insensitive: some headings are uppercased by CSS, which innerText reflects.
  if (waitText) {
    await page.waitForFunction((t) => document.body.innerText.toLowerCase().includes(t.toLowerCase()), { timeout: 15000 }, waitText);
  }
  await check(page, name, options);
}

try {
  // ---- Data: an active tenancy with an inspection, a repair, a payment and an agreement ----
  const ashaEmail = `asha.${run}@example.com`;
  const raviEmail = `ravi.${run}@example.com`;
  const asha = await apiLogin(ashaEmail, "Asha Rao");
  const ravi = await apiLogin(raviEmail, "Ravi Kumar");
  const today = new Date(Date.now() + 5.5 * 3600_000).toISOString().slice(0, 10);
  const tenancy = await api("POST", "/api/v1/tenancies", asha, {
    myRole: "TENANT", layout: "BHK_1",
    property: { nickname: "Whitefield 1BHK", addressLine1: "3, ITPL Main Road", city: "Bengaluru", state: "Karnataka", pincode: "560066", propertyType: "APARTMENT" },
    terms: { monthlyRentPaise: 2_200_000, securityDepositPaise: 6_600_000, rentDueDay: 5, startDate: today, noticePeriodDays: 30 },
  });
  const t = tenancy.id;
  const invite = await api("POST", `/api/v1/tenancies/${t}/invites`, asha, { role: "LANDLORD" });
  await api("POST", `/api/v1/invites/${invite.token}/accept`, ravi);
  await api("POST", `/api/v1/tenancies/${t}/confirm`, ravi, { termsVersion: 1 });
  await api("POST", `/api/v1/tenancies/${t}/inspections`, asha, { type: "MOVE_IN" });
  const ticket = await api("POST", `/api/v1/tenancies/${t}/repairs`, asha,
    { title: "Bathroom tap leaking", description: "Drips all night", category: "PLUMBING", urgency: "NORMAL", roomName: "Bathroom" });
  const rent = await api("POST", `/api/v1/tenancies/${t}/rent/payments`, ravi,
    { amountPaise: 2_200_000, method: "UPI", paidOn: today, payerId: tenancy.members.find((m) => m.isMe).userId, reference: "UPI-1" });
  const receipt = rent.payments.find((p) => p.receiptNumber);
  const pdf = await fetch(`${E2E.apiUrl}/api/v1/tenancies/${t}/rent/payments/${receipt.id}/receipt.pdf`, { headers: { Authorization: `Bearer ${asha}` } });
  const code = pdf.headers.get("x-rentora-document-code");
  await api("POST", `/api/v1/tenancies/${t}/agreement/text`, asha, {
    title: "Rental agreement",
    text: "1. The monthly rent is Rs. 22,000 payable on or before the 5th of every month. 2. The security deposit is Rs. 66,000 and is refundable at the end of the tenancy after deducting unpaid dues. 3. Either party may end this agreement with 30 days' written notice. 4. The tenant shall not sublet the premises.",
  });

  for (const [label, width, height] of [["desktop", 1366, 900], ["phone", 390, 844]]) {
    const ctx = await browser.createBrowserContext();
    const page = await ctx.newPage();
    page.on("pageerror", (e) => errors.push(`${label}: ${e.message}`));
    await page.setViewport({ width, height, isMobile: width < 500, hasTouch: width < 500 });

    // ---- Signed out ----
    await visit(page, "/", `${label} landing`, "Rentora");
    await visit(page, "/login", `${label} login`, "Email me a code");
    await visit(page, "/privacy", `${label} privacy`, "Your data in Rentora");
    await visit(page, "/terms", `${label} terms`, "Using Rentora");
    await visit(page, "/verify", `${label} verify`, "genuine");
    await visit(page, "/demo", `${label} demo`, "A sample tenancy");
    await visit(page, "/offline", `${label} offline`, "You're offline");
    await visit(page, `/verify/${code}`, `${label} verify code`, "Rentora");

    // ---- Signing up: the code step and the welcome step ----
    const newcomer = `nina.${label}.${run}@example.com`;
    await page.goto(`${BASE}/login`);
    await page.type("#email", newcomer);
    const seen = codeCount(newcomer);
    await page.evaluate(() => [...document.querySelectorAll("button")].find((b) => b.textContent.includes("Email me a code")).click());
    await page.waitForSelector('[aria-label="Digit 1 of 6"]');
    await check(page, `${label} login code`);
    await page.click('[aria-label="Digit 1 of 6"]');
    await page.keyboard.type(await nextCode(newcomer, seen), { delay: 30 });
    await page.waitForSelector("#displayName", { timeout: 15000 });
    await check(page, `${label} welcome`);
    // Logged in as the newcomer: sign out by starting a fresh context for Asha.
    await ctx.close();

    const ctxA = await browser.createBrowserContext();
    const a = await ctxA.newPage();
    a.on("pageerror", (e) => errors.push(`${label} asha: ${e.message}`));
    await a.setViewport({ width, height, isMobile: width < 500, hasTouch: width < 500 });
    await a.goto(`${BASE}/login`);
    await loginAny(a, ashaEmail, "Asha Rao");
    await textHas(a, "Whitefield 1BHK");
    await check(a, `${label} home`);
    await visit(a, "/app/tenancies/new", `${label} new tenancy`, "Property");
    await visit(a, `/app/tenancies/${t}`, `${label} tenancy`, "Whitefield 1BHK");
    await visit(a, `/app/tenancies/${t}/rooms`, `${label} rooms`, "Bedroom");
    await visit(a, `/app/tenancies/${t}/inspection`, `${label} inspection`, "Living");
    await visit(a, `/app/tenancies/${t}/rent`, `${label} rent`, "UPI-1");
    await visit(a, `/app/tenancies/${t}/repairs`, `${label} repairs`, "Bathroom tap leaking");
    await visit(a, `/app/tenancies/${t}/repairs/${ticket.summary.id}`, `${label} repair ticket`, "Drips all night");
    await visit(a, `/app/tenancies/${t}/move-out`, `${label} move-out`, "notice");
    await visit(a, `/app/tenancies/${t}/settlement`, `${label} settlement`, "deposit");
    await visit(a, `/app/tenancies/${t}/agreement`, `${label} agreement`, "Rental agreement");
    await visit(a, `/app/tenancies/${t}/activity`, `${label} activity`, "Asha Rao");
    await visit(a, "/app/notifications", `${label} notifications`, "Notifications");
    await visit(a, "/app/profile", `${label} profile`, "Your data");
    // Interactive states: errors on a form, the notification panel, an open inspection item, the delete step.
    await a.goto(`${BASE}/app/tenancies/new`, { waitUntil: "networkidle0" });
    await a.evaluate(() => [...document.querySelectorAll("button")].find((b) => b.textContent.includes("Create tenancy")).click());
    await a.waitForFunction(() => document.querySelector('[aria-invalid="true"]'), { timeout: 10000 });
    await check(a, `${label} new tenancy with errors`);
    await a.goto(`${BASE}/app/tenancies/${t}/inspection`, { waitUntil: "networkidle0" });
    await a.waitForSelector('[role="radiogroup"]', { timeout: 15000 });
    await a.click('[role="radiogroup"] [role="radio"]');
    await sleep(600);
    await check(a, `${label} inspection item edited`);
    await a.click('button[aria-label^="Notifications"]');
    await a.waitForSelector('[aria-label="Latest notifications"]', { timeout: 10000 });
    await check(a, `${label} notification panel`, { include: '[aria-label="Latest notifications"]' });
    await a.keyboard.press("Escape");
    await a.goto(`${BASE}/app/profile`, { waitUntil: "networkidle0" });
    await a.evaluate(() => [...document.querySelectorAll("button")].find((b) => b.textContent.includes("Delete my account")).click());
    await textHas(a, "can't delete your account while a tenancy is in progress");
    await check(a, `${label} delete account blocked`);

    // The account menu, open.
    await a.goto(`${BASE}/app`, { waitUntil: "networkidle0" });
    await a.click('button[aria-haspopup="menu"]');
    await a.waitForSelector('[role="menu"]');
    // The open menu on its own: the page behind it is covered on purpose.
    await check(a, `${label} account menu`, { include: '[role="menu"]' });
    if (label === "desktop") await a.screenshot({ path: `${shots}/m12-account-menu.png` });
    await ctxA.close();
  }

  // ---- The API reference page (Swagger UI, served by the API under its own CSP) ----
  {
    const ctxDocs = await browser.createBrowserContext();
    const docs = await ctxDocs.newPage();
    const blocked = [];
    docs.on("console", (m) => { if (/Content Security Policy|Refused to/i.test(m.text())) blocked.push(m.text()); });
    docs.on("pageerror", (e) => errors.push("api docs: " + e.message));
    await docs.setViewport({ width: 1366, height: 900 });
    await docs.goto(`${E2E.apiUrl}/api/docs`, { waitUntil: "networkidle0" });
    await textHas(docs, "Rentora API");
    await textHas(docs, "tenancy");
    await docs.screenshot({ path: `${shots}/m12-api-docs.png` });
    if (blocked.length) throw new Error("API docs page blocked by its CSP: " + blocked.join(" | "));
    console.log("API reference page renders under its CSP");
    await ctxDocs.close();
  }

  // ---- The terms gate, for an account that hasn't accepted the current terms ----
  const omarEmail = `omar.${run}@example.com`;
  await apiLogin(omarEmail, "Omar Sheikh", { acceptTerms: false });
  const ctxO = await browser.createBrowserContext();
  const o = await ctxO.newPage();
  await o.setViewport({ width: 1366, height: 900 });
  await o.goto(`${BASE}/login`);
  await loginAny(o, omarEmail, "Omar Sheikh").catch(() => undefined);
  await textHas(o, "Our terms and privacy notice");
  await check(o, "desktop terms gate");
  await ctxO.close();

  // ---- Admin panel ----
  const ctxAdmin = await browser.createBrowserContext();
  const admin = await ctxAdmin.newPage();
  await admin.setViewport({ width: 1366, height: 900 });
  await admin.goto(`${BASE}/login`);
  await loginAny(admin, "admin@rentora.e2e", "Admin");
  await visit(admin, "/app/admin", "desktop admin", "at a glance");

  // ---- Keyboard (signed in as the administrator: login codes per email are rate limited) ----
  const k = admin;
  await k.goto(`${BASE}/app`, { waitUntil: "networkidle0" });
  await sleep(500);
  // First Tab lands on the skip link, which moves focus to the main content.
  await k.keyboard.press("Tab");
  const first = await k.evaluate(() => ({ text: document.activeElement?.textContent?.trim(), href: document.activeElement?.getAttribute("href") }));
  if (!/skip to (main )?content/i.test(first.text ?? "")) throw new Error("first Tab should reach a skip link, got: " + JSON.stringify(first));
  await k.keyboard.press("Enter");
  await sleep(200);
  const afterSkip = await k.evaluate(() => document.activeElement?.id || document.activeElement?.tagName);
  if (afterSkip !== "main-content") throw new Error("skip link should focus #main-content, focused: " + afterSkip);
  // Focus is visible: the focused control draws an outline or ring.
  await k.keyboard.press("Tab");
  const ring = await k.evaluate(() => {
    const s = getComputedStyle(document.activeElement);
    return { outline: s.outlineStyle !== "none" && parseFloat(s.outlineWidth) > 0, shadow: s.boxShadow !== "none", tag: document.activeElement.tagName };
  });
  if (!ring.outline && !ring.shadow) throw new Error("focused element shows no focus indicator: " + JSON.stringify(ring));
  await k.screenshot({ path: `${shots}/m12-focus.png` });
  console.log("keyboard: skip link works, focus is visible");

  // The account menu: Enter opens it on the first item, arrows move, Escape closes it back onto the button.
  await k.focus('button[aria-haspopup="menu"]');
  await k.keyboard.press("Enter");
  await k.waitForSelector('[role="menu"]');
  await sleep(100);
  const firstItem = await k.evaluate(() => document.activeElement?.textContent?.trim());
  await k.keyboard.press("ArrowDown");
  const secondItem = await k.evaluate(() => document.activeElement?.textContent?.trim());
  await k.keyboard.press("End");
  const lastItem = await k.evaluate(() => document.activeElement?.textContent?.trim());
  await k.keyboard.press("Escape");
  await sleep(100);
  const back = await k.evaluate(() => ({ popup: document.activeElement?.getAttribute("aria-haspopup"), open: !!document.querySelector('[role="menu"]') }));
  // The administrator's menu: Profile, Admin, Log out.
  if (firstItem !== "Profile" || secondItem !== "Admin" || lastItem !== "Log out" || back.popup !== "menu" || back.open) {
    throw new Error("account menu keyboard: " + JSON.stringify({ firstItem, secondItem, lastItem, back }));
  }
  console.log("keyboard: account menu opens on its first item, arrows move, Escape returns focus");

  fs.writeFileSync(`${E2E.shots}/../a11y-report.txt`, report.join("\n") + "\n");
  if (errors.length) throw new Error("page errors: " + errors.join(" | "));
  if (failures.length) throw new Error("serious or critical accessibility violations:\n" + failures.join("\n"));
  console.log(`E2E M12 accessibility OK (${report.length} page(s) with minor findings, see .run/a11y-report.txt)`);
} catch (e) {
  console.error("E2E FAILED", e.message);
  fs.writeFileSync(`${E2E.shots}/../a11y-report.txt`, report.join("\n") + "\n");
  process.exitCode = 1;
} finally {
  await browser.close();
}
