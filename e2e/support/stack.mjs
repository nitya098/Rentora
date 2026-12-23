// Starts and stops everything the browser tests run against, on Windows, macOS and Linux:
// the email catcher, a stand-in AI provider, the API (the built jar) and the web app (the production build).
// PostgreSQL and Redis must already be running (`docker compose up -d`).
//
//   node e2e/support/stack.mjs start     start, and wait until the API and web app answer
//   node e2e/support/stack.mjs stop      stop exactly what `start` started (whole process trees)
//   node e2e/support/stack.mjs status    what is running, and whether the ports answer
//
// The processes it starts are recorded in <work dir>/stack.json, and only those are ever stopped.
import { spawn, spawnSync } from "node:child_process";
import fs from "node:fs";
import net from "node:net";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { workDir } from "./work-dir.mjs";

const E2E = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const ROOT = path.resolve(E2E, "..");
const WORK = workDir();
const STATE = path.join(WORK, "stack.json");
const WINDOWS = process.platform === "win32";

const API_PORT = 8081;
const WEB_PORT = 3000;
const SMTP_PORT = 1025;
const AI_PORT = 5600;
const API_URL = `http://localhost:${API_PORT}`;
const WEB_URL = `http://localhost:${WEB_PORT}`;

// ---- Small helpers ----

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function portOpen(port, host = "127.0.0.1") {
  return new Promise((resolve) => {
    const socket = net.connect({ port, host });
    socket.setTimeout(1000);
    socket.once("connect", () => (socket.destroy(), resolve(true)));
    socket.once("timeout", () => (socket.destroy(), resolve(false)));
    socket.once("error", () => resolve(false));
  });
}

async function answers(url) {
  try {
    const res = await fetch(url, { signal: AbortSignal.timeout(3000), redirect: "manual" });
    return res.status < 500;
  } catch {
    return false;
  }
}

function alive(pid) {
  try {
    process.kill(pid, 0);
    return true;
  } catch (e) {
    return e.code === "EPERM";
  }
}

function readState() {
  try {
    return JSON.parse(fs.readFileSync(STATE, "utf8"));
  } catch {
    return {};
  }
}

const writeState = (state) => fs.writeFileSync(STATE, JSON.stringify(state, null, 2));

/** host and port from a JDBC or redis URL, with defaults matching docker-compose.yml. */
function endpoint(url, fallbackPort) {
  const m = /\/\/(?:[^@/]*@)?([^:/?]+)(?::(\d+))?/.exec(url ?? "");
  return { host: m?.[1] ?? "localhost", port: Number(m?.[2] ?? fallbackPort) };
}

function fail(message) {
  console.error(`\n${message}\n`);
  process.exit(1);
}

/** The end of a log, without stack-trace frames, so the cause ("Caused by: …", "Description: …") is visible. */
function tail(file, lines = 30) {
  try {
    return fs.readFileSync(file, "utf8").trimEnd().split(/\r?\n/)
      .filter((l) => !/^\s+(at |\.\.\. \d+ (more|common frames))/.test(l))
      .slice(-lines).join("\n");
  } catch {
    return "(no log)";
  }
}

// ---- Stopping ----

/** The command line of a running process, or null if it can't be read. */
function commandLine(pid) {
  try {
    if (process.platform === "linux") return fs.readFileSync(`/proc/${pid}/cmdline`, "utf8").replaceAll("\0", " ");
    if (WINDOWS) {
      const out = spawnSync("powershell.exe", ["-NoProfile", "-NonInteractive", "-Command",
        `(Get-CimInstance Win32_Process -Filter "ProcessId=${Number(pid)}").CommandLine`], { encoding: "utf8", windowsHide: true });
      return out.status === 0 ? out.stdout : null;
    }
    const out = spawnSync("ps", ["-o", "command=", "-p", String(pid)], { encoding: "utf8" });
    return out.status === 0 ? out.stdout : null;
  } catch {
    return null;
  }
}

/**
 * Still the process we started? Guards against a recycled process ID. If the command line can't be read (no
 * PowerShell, say), trust the record only if it was made since the machine last started.
 */
function ours(info, startedAt) {
  if (!alive(info.pid)) return false;
  const line = commandLine(info.pid);
  if (line !== null) return line.includes(info.marker);
  return Date.parse(startedAt ?? 0) > Date.now() - os.uptime() * 1000;
}

/** Stops a process and everything it started. */
function killTree(pid) {
  if (!alive(pid)) return;
  if (WINDOWS) {
    // /T: the whole tree (java, node and their children); /F: don't wait for a console that has none.
    spawnSync("taskkill", ["/PID", String(pid), "/T", "/F"], { stdio: "ignore", windowsHide: true });
    return;
  }
  // Started detached, so each one leads its own process group: signal the group, children included.
  try {
    process.kill(-pid, "SIGTERM");
  } catch {
    try {
      process.kill(pid, "SIGTERM");
    } catch {
      /* already gone */
    }
  }
}

function forceKill(pid) {
  if (WINDOWS || !alive(pid)) return;
  try {
    process.kill(-pid, "SIGKILL");
  } catch {
    try {
      process.kill(pid, "SIGKILL");
    } catch {
      /* already gone */
    }
  }
}

async function stop({ quiet = false } = {}) {
  const state = readState();
  const entries = Object.entries(state.processes ?? {}).filter(([name, info]) => {
    if (ours(info, state.startedAt)) return true;
    if (alive(info.pid) && !quiet) console.log(`Not stopping pid ${info.pid}: it is no longer the ${name} process started here`);
    return false;
  });
  for (const [, info] of entries) killTree(info.pid);
  for (let i = 0; i < 40 && entries.some(([, info]) => alive(info.pid)); i++) await sleep(250);
  for (const [, info] of entries) forceKill(info.pid);
  fs.rmSync(STATE, { force: true });

  // Anything still listening was not started by this script: report it, never kill it.
  const busy = [];
  for (const port of [API_PORT, WEB_PORT, SMTP_PORT, AI_PORT]) {
    for (let i = 0; i < 20 && (await portOpen(port)); i++) await sleep(250);
    if (await portOpen(port)) busy.push(port);
  }
  if (!quiet) {
    console.log(entries.length ? `Stopped ${entries.map(([name]) => name).join(", ")}` : "Nothing was running");
    if (busy.length) console.log(`Still in use by another program: port ${busy.join(", ")}`);
  }
  return busy;
}

// ---- Starting ----

/** Newest modification time of any file under these paths (directories walked). */
function newestSource(paths) {
  let newest = 0;
  const visit = (p) => {
    let st;
    try {
      st = fs.statSync(p);
    } catch {
      return;
    }
    if (st.isDirectory()) for (const entry of fs.readdirSync(p)) visit(path.join(p, entry));
    else newest = Math.max(newest, st.mtimeMs);
  };
  paths.forEach(visit);
  return newest;
}

/** When a build was made: the newest of its marker files (any can carry a fixed, reproducible timestamp). */
function builtAt(files) {
  return Math.max(0, ...files.map((f) => (fs.existsSync(f) ? fs.statSync(f).mtimeMs : 0)));
}

/**
 * The API jar for the version in api/pom.xml. Not "the newest jar": Spring Boot writes jars with a fixed,
 * reproducible timestamp (1980-01-01), so an old rentora-api-0.1.0.jar and a new 2.0.0 one look the same age.
 */
function apiJar() {
  const pom = fs.readFileSync(path.join(ROOT, "api", "pom.xml"), "utf8");
  const version = /<artifactId>rentora-api<\/artifactId>\s*<version>([^<]+)<\/version>/.exec(pom)?.[1];
  if (!version) fail("Couldn't read the API version from api/pom.xml.");
  const target = path.join(ROOT, "api", "target");
  const jar = path.join(target, `rentora-api-${version}.jar`);
  if (!fs.existsSync(jar)) fail(`No API jar for version ${version}. Build it first:  cd api; mvn -q package -DskipTests`);
  const built = builtAt([jar, `${jar}.original`, path.join(target, "maven-archiver", "pom.properties")]);
  const changed = newestSource([path.join(ROOT, "api", "src", "main"), path.join(ROOT, "api", "pom.xml")]);
  if (changed > built) fail(`The API jar is older than the API's source code (changed ${new Date(changed).toLocaleString()}). Rebuild it:  cd api; mvn -q package -DskipTests`);
  return jar;
}

function java() {
  const home = process.env.JAVA_HOME;
  const candidate = home && path.join(home, "bin", WINDOWS ? "java.exe" : "java");
  const bin = candidate && fs.existsSync(candidate) ? candidate : "java";
  const version = spawnSync(bin, ["-version"], { encoding: "utf8", windowsHide: true });
  if (version.error) fail("Java not found. Install Java 21 and put it on PATH, or set JAVA_HOME.");
  const major = Number(/version "(\d+)/.exec(version.stderr)?.[1] ?? 0);
  if (major < 21) fail(`Java ${major || "?"} found at ${bin}; Rentora needs Java 21. Set JAVA_HOME to a JDK 21.`);
  return bin;
}

function launch(state, name, command, args, { cwd = ROOT, env = {} } = {}) {
  const log = fs.openSync(path.join(WORK, "logs", `${name}.log`), "w");
  const child = spawn(command, args, {
    cwd,
    env: { ...process.env, E2E_WORK_DIR: WORK, ...env },
    stdio: ["ignore", log, log],
    detached: true, // its own process group (POSIX) and no shared console (Windows), so it outlives this script
    windowsHide: true,
  });
  child.unref();
  fs.closeSync(log);
  // marker: a part of the command line that identifies this process later (see `ours`).
  state.processes[name] = { pid: child.pid, marker: path.basename(args.find((a) => a.endsWith(".jar") || a.endsWith(".mjs") || a.endsWith("next")) ?? command) };
  writeState(state); // record each one at once, so `stop` can clean up even if a later step fails
}

async function start() {
  // Refuse to start twice, or on top of something else: the old e2e stack once kept an email catcher running
  // that swallowed the next run's login codes.
  const previous = readState();
  if (Object.values(previous.processes ?? {}).some((p) => ours(p, previous.startedAt))) {
    fail("The test stack is already running. Stop it first:  node e2e/support/stack.mjs stop");
  }
  const taken = [];
  for (const port of [API_PORT, WEB_PORT, SMTP_PORT, AI_PORT]) if (await portOpen(port)) taken.push(port);
  if (taken.length) fail(`Port ${taken.join(", ")} already in use. Stop whatever uses it (another API, \`npm run dev\`, Mailpit…) and try again.`);

  const db = endpoint(process.env.DATABASE_URL, 5433);
  const redis = endpoint(process.env.REDIS_URL, 6379);
  if (!(await portOpen(db.port, db.host))) fail(`PostgreSQL isn't answering on ${db.host}:${db.port}. Start it:  docker compose up -d`);
  if (!(await portOpen(redis.port, redis.host))) fail(`Redis isn't answering on ${redis.host}:${redis.port}. Start it:  docker compose up -d`);

  const jar = apiJar();
  const javaBin = java();
  const nextBin = path.join(ROOT, "web", "node_modules", "next", "dist", "bin", "next");
  if (!fs.existsSync(nextBin)) fail("The web app's dependencies aren't installed:  cd web; npm ci");
  const buildId = path.join(ROOT, "web", ".next", "BUILD_ID");
  if (!fs.existsSync(buildId)) fail("The web app isn't built:  cd web; npm run build");
  const web = (...p) => path.join(ROOT, "web", ...p);
  const webChanged = newestSource([web("src"), web("public"), web("next.config.ts"), web("package-lock.json")]);
  if (webChanged > builtAt([buildId])) fail("The web build is older than the web app's source code. Rebuild it:  cd web; npm run build");

  fs.mkdirSync(path.join(WORK, "logs"), { recursive: true });
  fs.mkdirSync(path.join(WORK, "photos"), { recursive: true });
  fs.writeFileSync(path.join(WORK, "mail.log"), "");
  fs.writeFileSync(path.join(WORK, "ai-requests.log"), "");

  const state = { startedAt: new Date().toISOString(), processes: {} };
  writeState(state);
  const node = process.execPath;
  launch(state, "smtp", node, [path.join(E2E, "support", "smtp.mjs")]);
  launch(state, "fake-ai", node, [path.join(E2E, "support", "fake-ai.mjs")]);
  launch(state, "api", javaBin, ["-jar", jar], {
    env: {
      RENTORA_COOKIE_SECURE: "false",
      RENTORA_STORAGE_ROOT: path.join(WORK, "photos"),
      MAIL_HOST: "127.0.0.1",
      MAIL_PORT: String(SMTP_PORT),
      // The whole suite signs in more people from one address than production allows in 15 minutes, and specs 08
      // and 11 sign in the same administrator, so running the suite twice within 15 minutes would exceed the
      // 3 codes per email that production allows.
      RENTORA_AUTH_OTP_REQUESTSPERIP: "1000",
      RENTORA_AUTH_OTP_VERIFICATIONSPERIP: "1000",
      RENTORA_AUTH_OTP_REQUESTSPEREMAIL: "50",
      RENTORA_ADMIN_EMAILS: process.env.E2E_ADMIN_EMAIL ?? "admin@rentora.e2e",
      RENTORA_METRICS_TOKEN: "e2e-metrics-token-0123456789abcdef0123",
      RENTORA_DEMO_ENABLED: "true",
      RENTORA_DEMO_PER_IP_PER_HOUR: "100",
      RENTORA_AI_PROVIDER: "OPENAI_COMPATIBLE",
      RENTORA_AI_BASE_URL: `http://127.0.0.1:${AI_PORT}/v1`,
      RENTORA_AI_API_KEY: "fake-key",
      RENTORA_AI_MODEL: "fake-gemini",
      RENTORA_AI_PROVIDER_NAME: "Fake Gemini",
    },
  });
  launch(state, "web", node, [nextBin, "start", "-p", String(WEB_PORT)], {
    cwd: path.join(ROOT, "web"),
    env: { API_PROXY_TARGET: process.env.E2E_API_URL ?? API_URL },
  });

  const deadline = Date.now() + 180_000;
  while (Date.now() < deadline) {
    const exited = Object.entries(state.processes).find(([, p]) => !alive(p.pid));
    if (exited) {
      const [name] = exited;
      await stop({ quiet: true });
      fail(`The ${name} process exited during start-up. Last lines of ${path.join(WORK, "logs", name + ".log")}:\n\n${tail(path.join(WORK, "logs", name + ".log"))}`);
    }
    if ((await answers(`${API_URL}/actuator/health/readiness`)) && (await answers(`${WEB_URL}/`)) && (await portOpen(SMTP_PORT)) && (await portOpen(AI_PORT))) {
      console.log(`Stack is up: web ${WEB_URL}, API ${API_URL} (logs in ${path.join(WORK, "logs")})`);
      return;
    }
    await sleep(1000);
  }
  await stop({ quiet: true });
  fail(`The stack didn't start within 3 minutes. Last lines of the API log:\n\n${tail(path.join(WORK, "logs", "api.log"))}`);
}

async function status() {
  const state = readState();
  for (const [name, p] of Object.entries(state.processes ?? {})) {
    console.log(`${name.padEnd(8)} pid ${p.pid} ${ours(p, state.startedAt) ? "running" : "not running"}`);
  }
  for (const [name, port] of [["api", API_PORT], ["web", WEB_PORT], ["smtp", SMTP_PORT], ["fake-ai", AI_PORT]]) {
    console.log(`port ${String(port).padEnd(5)} (${name}) ${(await portOpen(port)) ? "open" : "closed"}`);
  }
}

const command = process.argv[2];
if (command === "start") await start();
else if (command === "stop") {
  if ((await stop()).length) process.exitCode = 1;
} else if (command === "status") await status();
else fail("Usage: node e2e/support/stack.mjs start | stop | status");
