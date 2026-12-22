/** Mirrors AgreementViews.java and Analysis.java. */
export type TermKey =
  | "MONTHLY_RENT"
  | "SECURITY_DEPOSIT"
  | "MAINTENANCE"
  | "RENT_DUE_DAY"
  | "START_DATE"
  | "DURATION"
  | "LOCK_IN"
  | "NOTICE_PERIOD"
  | "RENT_ESCALATION"
  | "DEPOSIT_REFUND"
  | "UTILITIES"
  | "LATE_PAYMENT";

export type Severity = "INFO" | "CAUTION" | "WARNING";

export type Point = { text: string; evidence: string | null; citations: number[]; verified: boolean };

export type Term = {
  key: TermKey;
  label: string;
  unit: string;
  amount: number | null;
  date: string | null;
  /** Formatted value ("₹25,000", "30 days"), or null for text-only terms. */
  value: string | null;
  summary: string;
  evidence: string | null;
  citations: number[];
  verified: boolean;
};

export type WatchOut = {
  code: string;
  title: string;
  explanation: string;
  severity: Severity;
  evidence: string | null;
  citations: number[];
  verified: boolean;
};

export type Analysis = {
  id: string;
  engine: "rules" | "ai";
  model: string | null;
  createdAt: string;
  requestedBy: string;
  summary: Point[];
  terms: Term[];
  watchOuts: WatchOut[];
  notes: string[];
  verifiedCount: number;
  itemCount: number;
};

export type Comparison = {
  key: TermKey;
  label: string;
  agreement: string | null;
  rentora: string;
  status: "MATCH" | "DIFFERS" | "NOT_IN_RENTORA";
  citations: number[];
  verified: boolean;
};

export type Question = {
  id: string;
  question: string;
  askedAt: string;
  answered: boolean;
  answer: string;
  evidence: string | null;
  citations: number[];
  verified: boolean;
  relevant: number[];
  engine: string;
};

export type ClauseRef = { number: number; label: string; page: number; text: string };

export type Agreement = {
  document: {
    id: string;
    source: "PDF" | "TEXT";
    fileName: string;
    pageCount: number;
    uploadedBy: string;
    uploadedByMe: boolean;
    uploadedAt: string;
    hasFile: boolean;
  } | null;
  clauses: ClauseRef[];
  analysis: Analysis | null;
  comparison: Comparison[];
  questions: Question[];
  ai: { enabled: boolean; providerName: string | null };
  actions: { upload: boolean; delete: boolean; analyze: boolean; ask: boolean };
};

export const MAX_PDF_BYTES = 10 * 1024 * 1024;

/** Who read the agreement, in words. */
export function readerLabel(analysis: Pick<Analysis, "engine" | "model">): string {
  return analysis.engine === "ai" && analysis.model ? `Read by ${analysis.model}, checked against the text` : "Read by Rentora's built-in reader";
}
