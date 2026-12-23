// Load test for the Rentora API. No dependencies: Node 22+ only.
//
// Sets up PAIRS tenancies (a tenant and a landlord each, confirmed and active), then runs virtual users in
// stages. Each virtual user acts for one tenancy, in a loop with no pause: the screens people open most
// (home, tenancy, rent, repairs, agreement), plus some writes (a repair report and an offline rent payment
// recorded by the landlord, which posts to the double-entry ledger).
//
// Usage:   node load/run.mjs
// Env:     API_URL (default http://localhost:8081), MAIL_LOG (path of the e2e mail catcher's log, used to
//          read login codes), STAGES (e.g. "10:30,25:30,50:30" = users:seconds), PAIRS (default 10)
import fs from "node:fs";
import { fileURLToPath } from "node:url";

const API = process.env.API_URL ?? "http://localhost:8081";
// fileURLToPath, not URL.pathname: on Windows the latter is "/D:/…", which isn't a path.
const MAIL_LOG = process.env.MAIL_LOG ?? fileURLToPath(new URL("../e2e/.run/mail.log", import.meta.url));
const STAGES = (process.env.STAGES ?? "10:30,25:30,50:30").split(",").map((s) => s.split(":").map(Number));
const PAIRS = Number(process.env.PAIRS ?? 10);
const run = Date.now();
// India date: payments can't be dated in the future.
const today = new Date(Date.now() + 5.5 * 3600_000).toISOString().slice(0, 10);

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function call(method, path, token, body) {
  const res = await fetch(API + path, {
    method,
    headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${text.slice(0, 200)}`);
  return text ? JSON.parse(text) : null;
}

function lastCode(email) {
  for (let i = 0; i < 40; i++) {
    const lines = fs.existsSync(MAIL_LOG) ? fs.readFileSync(MAIL_LOG, "utf8").trim().split("\n").filter(Boolean) : [];
    const mail = lines.map((l) => JSON.parse(l)).filter((m) => m.to.includes(email)).at(-1);
    if (mail) return mail.body.match(/login code is: (\d{6})/)[1];
    Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 250);
  }
  throw new Error("No login code for " + email);
}

async function user(name) {
  const email = `load.${name}.${run}@example.com`;
  await call("POST", "/api/v1/auth/otp/request", null, { email });
  const session = await call("POST", "/api/v1/auth/otp/verify", null, { email, code: lastCode(email) });
  await call("PATCH", "/api/v1/me", session.accessToken, { displayName: name });
  return session.accessToken;
}

async function pair(i) {
  const tenant = await user(`tenant${i}`);
  const landlord = await user(`landlord${i}`);
  const tenancy = await call("POST", "/api/v1/tenancies", tenant, {
    myRole: "TENANT", layout: "BHK_1",
    property: { nickname: `Load ${i}`, addressLine1: `${i}, Test Road`, city: "Bengaluru", state: "Karnataka", pincode: "560001", propertyType: "APARTMENT" },
    terms: { monthlyRentPaise: 2_000_000, securityDepositPaise: 6_000_000, rentDueDay: 5, startDate: "2026-01-01", noticePeriodDays: 30 },
  });
  const invite = await call("POST", `/api/v1/tenancies/${tenancy.id}/invites`, tenant, { role: "LANDLORD" });
  await call("POST", `/api/v1/invites/${invite.token}/accept`, landlord);
  await call("POST", `/api/v1/tenancies/${tenancy.id}/confirm`, landlord, { termsVersion: 1 });
  return { id: tenancy.id, tenant, landlord };
}

// ---- measurement ----
const samples = new Map(); // name -> { ms: number[], errors: number }
function record(name, ms, ok) {
  const s = samples.get(name) ?? { ms: [], errors: 0 };
  s.ms.push(ms);
  if (!ok) s.errors++;
  samples.set(name, s);
}
async function timed(name, f) {
  const start = performance.now();
  try {
    await f();
    record(name, performance.now() - start, true);
  } catch (e) {
    record(name, performance.now() - start, false);
    if (samples.get(name).errors <= 3) console.error(e.message);
  }
}

async function iteration(t, n) {
  const base = `/api/v1/tenancies/${t.id}`;
  await timed("GET /me", () => call("GET", "/api/v1/me", t.tenant));
  await timed("GET /tenancies", () => call("GET", "/api/v1/tenancies", t.tenant));
  await timed("GET /tenancies/{id}", () => call("GET", base, t.tenant));
  await timed("GET …/rent", () => call("GET", `${base}/rent`, t.tenant));
  await timed("GET …/repairs", () => call("GET", `${base}/repairs`, t.tenant));
  await timed("GET …/agreement", () => call("GET", `${base}/agreement`, t.tenant));
  if (n % 10 === 0) {
    await timed("POST …/repairs", () => call("POST", `${base}/repairs`, t.tenant,
      { title: "Tap leaking", description: "Kitchen tap drips", category: "PLUMBING", urgency: "LOW" }));
  }
  if (n % 10 === 5) {
    await timed("POST …/rent/payments", () => call("POST", `${base}/rent/payments`, t.landlord,
      { amountPaise: 100_000, method: "CASH", paidOn: today }));
  }
}

function pct(sorted, p) {
  return sorted[Math.min(sorted.length - 1, Math.floor((p / 100) * sorted.length))];
}

function report(title, seconds) {
  const rows = [...samples.entries()].map(([name, s]) => {
    const sorted = [...s.ms].sort((a, b) => a - b);
    return { name, n: s.ms.length, errors: s.errors, p50: pct(sorted, 50), p95: pct(sorted, 95), p99: pct(sorted, 99), max: sorted.at(-1) };
  });
  const total = rows.reduce((a, r) => a + r.n, 0);
  const errors = rows.reduce((a, r) => a + r.errors, 0);
  const all = [...samples.values()].flatMap((s) => s.ms).sort((a, b) => a - b);
  let out = `\n### ${title}\n\n${total} requests in ${seconds}s = ${(total / seconds).toFixed(0)} req/s, ${errors} errors (${((errors / Math.max(total, 1)) * 100).toFixed(2)}%), `
    + `overall p50 ${pct(all, 50)?.toFixed(0)} ms, p95 ${pct(all, 95)?.toFixed(0)} ms, p99 ${pct(all, 99)?.toFixed(0)} ms\n\n`
    + "| Request | Count | Errors | p50 ms | p95 ms | p99 ms | Max ms |\n|---|---|---|---|---|---|---|\n";
  for (const r of rows) {
    out += `| ${r.name} | ${r.n} | ${r.errors} | ${r.p50.toFixed(0)} | ${r.p95.toFixed(0)} | ${r.p99.toFixed(0)} | ${r.max.toFixed(0)} |\n`;
  }
  return out;
}

console.log(`Setting up ${PAIRS} active tenancies against ${API}…`);
const tenancies = [];
for (let i = 0; i < PAIRS; i++) tenancies.push(await pair(i));

let output = `## Load test, ${new Date().toISOString()}\n\nAPI ${API}; ${PAIRS} tenancies; stages ${STAGES.map(([u, s]) => `${u} users × ${s}s`).join(", ")}.\n`;
for (const [users, seconds] of STAGES) {
  samples.clear();
  const until = Date.now() + seconds * 1000;
  await Promise.all(Array.from({ length: users }, async (_, v) => {
    const t = tenancies[v % tenancies.length];
    for (let n = v; Date.now() < until; n++) await iteration(t, n);
  }));
  const section = report(`${users} concurrent users`, seconds);
  console.log(section);
  output += section;
  await sleep(2000);
}
const outFile = process.env.LOAD_REPORT ?? fileURLToPath(new URL("./last-report.md", import.meta.url));
fs.writeFileSync(outFile, output);
console.log(`Report written to ${outFile}`);
