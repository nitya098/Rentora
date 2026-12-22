// Runs every spec in order (or the ones named on the command line) and reports a summary.
// Usage: node run.mjs            all specs
//        node run.mjs 04 07      specs whose file name starts with 04 or 07
import { spawn } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const filters = process.argv.slice(2);
const specs = fs.readdirSync(path.join(here, "specs")).filter((f) => f.endsWith(".mjs")).sort()
  .filter((f) => filters.length === 0 || filters.some((p) => f.startsWith(p)));

const results = [];
for (const spec of specs) {
  const started = Date.now();
  process.stdout.write(`\n=== ${spec}\n`);
  const code = await new Promise((resolve) => {
    const child = spawn(process.execPath, [path.join(here, "specs", spec)], { stdio: "inherit", cwd: here });
    const timer = setTimeout(() => child.kill("SIGKILL"), 6 * 60_000);
    child.on("exit", (c) => {
      clearTimeout(timer);
      resolve(c ?? 1);
    });
  });
  results.push({ spec, ok: code === 0, seconds: Math.round((Date.now() - started) / 1000) });
}

console.log("\nSummary");
for (const r of results) console.log(`${r.ok ? "PASS" : "FAIL"}  ${r.spec}  (${r.seconds}s)`);
const failed = results.filter((r) => !r.ok).length;
console.log(failed ? `\n${failed} of ${results.length} failed` : `\nAll ${results.length} passed`);
process.exit(failed ? 1 : 0);
