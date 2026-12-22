import type { InspectionStatus } from "@/lib/inspection/types";

/** Mirrors MoveOutViews.java. */
export type Notice = {
  id: string;
  givenByName: string;
  givenByRole: "LANDLORD" | "TENANT" | null;
  givenAt: string;
  moveOutDate: string;
  note: string | null;
  canWithdraw: boolean;
};

export type MoveOutOverview = {
  active: boolean;
  noticePeriodDays: number;
  agreedEndDate: string | null;
  lastDay: string | null;
  notice: Notice | null;
  canGiveNotice: boolean;
  earliestMoveOutDate: string;
  moveIn: { id: string; status: InspectionStatus } | null;
  moveOut: { id: string; status: InspectionStatus } | null;
  canStartInspection: boolean;
  inspectionBlockedReason: string | null;
  inspectionOpensOn: string | null;
};
