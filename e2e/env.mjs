// Settings shared by every spec. Override with environment variables (see docs/development.md, "Tests").
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const work = path.resolve(process.env.E2E_WORK_DIR ?? path.join(here, ".run"));

export const E2E = {
  baseUrl: process.env.E2E_BASE_URL ?? "http://localhost:3000",
  apiUrl: process.env.E2E_API_URL ?? "http://localhost:8081",
  chrome: process.env.CHROME_PATH ?? "/usr/bin/google-chrome",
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
