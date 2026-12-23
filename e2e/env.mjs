// Settings shared by every spec. Override with environment variables (see docs/development.md, "Browser tests").
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const work = path.resolve(process.env.E2E_WORK_DIR ?? path.join(here, ".run"));

/** Chrome (or Edge, which is Chromium too) in the usual places for each platform. Set CHROME_PATH to override. */
function findChrome() {
  const programFiles = [process.env.PROGRAMFILES, process.env["PROGRAMFILES(X86)"], process.env.LOCALAPPDATA].filter(Boolean);
  const candidates = {
    win32: programFiles.flatMap((dir) => [
      path.join(dir, "Google", "Chrome", "Application", "chrome.exe"),
      path.join(dir, "Microsoft", "Edge", "Application", "msedge.exe"),
    ]),
    darwin: ["/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge"],
    linux: ["/usr/bin/google-chrome", "/usr/bin/google-chrome-stable", "/usr/bin/chromium", "/usr/bin/chromium-browser", "/usr/bin/microsoft-edge"],
  }[process.platform] ?? [];
  const found = candidates.find((p) => fs.existsSync(p));
  if (!found) throw new Error(`Chrome not found in ${candidates.join(", ") || "the usual places"}. Set CHROME_PATH to its executable.`);
  return found;
}

export const E2E = {
  baseUrl: process.env.E2E_BASE_URL ?? "http://localhost:3000",
  apiUrl: process.env.E2E_API_URL ?? "http://localhost:8081",
  chrome: process.env.CHROME_PATH ?? findChrome(),
  /** Written by support/smtp.py: one JSON line per email. */
  mailLog: path.join(work, "mail.log"),
  /** Written by support/fake_ai.py: what the stand-in AI provider was sent. */
  aiLog: path.join(work, "ai-requests.log"),
  downloads: path.join(work, "downloads"),
  shots: path.join(work, "screenshots"),
  adminEmail: process.env.E2E_ADMIN_EMAIL ?? "admin@rentora.e2e",
  fixture: (name) => path.join(here, "fixtures", name),
};

fs.mkdirSync(E2E.shots, { recursive: true });
fs.mkdirSync(E2E.downloads, { recursive: true });
