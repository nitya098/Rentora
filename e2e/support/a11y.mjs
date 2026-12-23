// Accessibility audits with axe-core: WCAG 2.2 A and AA rules plus axe's best practices.
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const AXE = require.resolve("axe-core/axe.min.js");

/** Rules and impacts that fail the build. Moderate and minor findings are reported but don't fail. */
export const FAILING_IMPACTS = new Set(["serious", "critical"]);

/**
 * Runs axe on the current page. Returns { violations, failing }: every violation as
 * { id, impact, help, targets }, and the ones that fail the build.
 */
export async function audit(page, { include, exclude = [] } = {}) {
  if (!(await page.evaluate(() => typeof window.axe !== "undefined"))) {
    await page.addScriptTag({ path: AXE });
  }
  const results = await page.evaluate(async (include, exclude) => {
    const context = include ? { include: [include], exclude } : { exclude };
    const r = await window.axe.run(context, {
      runOnly: { type: "tag", values: ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa", "best-practice"] },
      resultTypes: ["violations"],
    });
    return r.violations.map((v) => ({
      id: v.id, impact: v.impact, help: v.help,
      targets: v.nodes.slice(0, 5).map((n) => `${n.target.join(" ")} — ${n.failureSummary?.split("\n")[1]?.trim() ?? ""}`),
      count: v.nodes.length,
    }));
  }, include ?? null, exclude);
  return { violations: results, failing: results.filter((v) => FAILING_IMPACTS.has(v.impact)) };
}

export function describe(name, violations) {
  return violations.map((v) => `  [${v.impact}] ${name}: ${v.id} (${v.count}) ${v.help}\n      ${v.targets.join("\n      ")}`).join("\n");
}
