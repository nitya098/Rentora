// Generates src/lib/api/schema.ts from the API contract (../contract/openapi.json), or with --check, fails if
// the committed file is out of date. The contract itself is checked against the API's code in the API build
// (OpenApiContractIT), so together they catch any drift between the API and the web app. See ADR 0016.
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import openapiTS, { astToString } from "openapi-typescript";

const here = path.dirname(fileURLToPath(import.meta.url));
const contract = path.resolve(here, "../../contract/openapi.json");
const target = path.resolve(here, "../src/lib/api/schema.ts");

const header = `/**
 * Generated from contract/openapi.json by \`npm run api:types\`. Do not edit by hand.
 * Import the named types from "@/lib/api/types" rather than from this file.
 */

`;

const ast = await openapiTS(new URL(`file://${contract}`), {
  // Every response property is listed as required in the contract; null only where the API sends it.
  defaultNonNullable: false,
  exportType: true,
  alphabetize: true,
  rootTypes: false,
});
const generated = header + astToString(ast);

if (process.argv.includes("--check")) {
  // Compared as LF, whatever line endings the checkout has.
  const current = fs.existsSync(target) ? fs.readFileSync(target, "utf8").replaceAll("\r\n", "\n") : "";
  if (current !== generated) {
    console.error(
      "src/lib/api/schema.ts is out of date with contract/openapi.json.\n" +
        "Run `npm run api:types` in web/ and commit the result.",
    );
    process.exit(1);
  }
  console.log("API types match contract/openapi.json");
} else {
  fs.writeFileSync(target, generated);
  console.log(`Wrote ${path.relative(process.cwd(), target)}`);
}
