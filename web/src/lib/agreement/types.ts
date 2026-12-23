import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type TermKey = Api<"TermKey">;
export type Severity = Api<"AnalysisSeverity">;
export type Point = Api<"AnalysisPoint">;
/** `value`: formatted ("₹25,000", "30 days"), or null for text-only terms. */
export type Term = Api<"AgreementTermView">;
export type WatchOut = Api<"AnalysisWatchOut">;
export type Analysis = Api<"AgreementAnalysisView">;
export type Comparison = Api<"AgreementComparison">;
export type Question = Api<"AgreementQuestionView">;
export type ClauseRef = Api<"AgreementClauseView">;
export type Agreement = Api<"AgreementView">;

export const MAX_PDF_BYTES = 10 * 1024 * 1024;

/** Who read the agreement, in words. */
export function readerLabel(analysis: Pick<Analysis, "engine" | "model">): string {
  return analysis.engine === "ai" && analysis.model ? `Read by ${analysis.model}, checked against the text` : "Read by Rentora's built-in reader";
}
