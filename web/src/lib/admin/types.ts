/** Mirrors AdminViews.java. */
export type Overview = {
  users: { total: number; activeLast30Days: number; newLast30Days: number; suspended: number };
  tenanciesByStatus: Record<string, number>;
  inspectionsByStatus: Record<string, number>;
  payments: { settledLast30Days: number; settledPaiseLast30Days: number; openOrders: number; awaitingConfirmation: number; webhookEventsLast30Days: number };
  repairsByStatus: Record<string, number>;
  settlementsByStatus: Record<string, number>;
  agreements: { documents: number; explanations: number; aiExplanations: number; questions: number; aiTokensLast30Days: number };
  signups: { day: string; count: number }[];
};

export type Component = { up: boolean; latencyMillis: number; detail: string };

export type SystemStatus = {
  environment: string;
  version: string;
  startedAt: string;
  database: Component;
  redis: Component;
  schemaVersion: string | null;
  storage: string;
  payments: string;
  ai: string;
  jobsEnabled: boolean;
  metricsEnabled: boolean;
};

export type UserRow = {
  id: string;
  email: string;
  displayName: string | null;
  createdAt: string;
  lastLoginAt: string | null;
  tenancies: number;
  admin: boolean;
  suspendedAt: string | null;
  suspendedReason: string | null;
};

export type UserPage = { users: UserRow[]; page: number; size: number; total: number };

export type AdminAction = { id: string; admin: string; action: string; target: string | null; detail: string; createdAt: string };

/** "PENDING_CONFIRMATION" → "Pending confirmation". */
export function statusLabel(status: string): string {
  const words = status.toLowerCase().replaceAll("_", " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}
