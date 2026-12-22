export type TenancyRef = { tenancyId: string; property: string; status: string };

/** What deleting the account would do now (GET /api/v1/me/delete). */
export type DeletionPreview = {
  allowed: boolean;
  blocking: TenancyRef[];
  draftsToCancel: TenancyRef[];
};
