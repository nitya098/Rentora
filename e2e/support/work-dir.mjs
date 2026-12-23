import path from "node:path";
import { fileURLToPath } from "node:url";

/** Where a test run keeps its logs, emails, photos and process list: E2E_WORK_DIR, or e2e/.run. */
export function workDir() {
  return path.resolve(process.env.E2E_WORK_DIR ?? path.join(path.dirname(fileURLToPath(import.meta.url)), "..", ".run"));
}
