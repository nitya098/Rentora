import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type TenancyStatus = Api<"TenancyStatus">;
export type TenancyRole = Api<"TenancyRole">;
export type PropertyType = Api<"PropertyType">;
export type RoomType = Api<"RoomType">;
export type ItemCategory = Api<"ItemCategory">;
export type Layout = Api<"RoomTemplatesLayout">;

export type PropertyInput = Api<"TenancyRequestsPropertyRequest">;
export type Property = Api<"TenancyPropertyView">;
export type Terms = Api<"TenancyTermsView">;
export type TermsInput = Api<"TenancyRequestsTermsRequest">;
export type CreateTenancyInput = Api<"TenancyRequestsCreateTenancyRequest">;
export type Member = Api<"TenancyMemberView">;
export type Item = Api<"TenancyItemView">;
export type Room = Api<"TenancyRoomView">;
export type Invite = Api<"TenancyInviteView">;
export type TenancyDetail = Api<"TenancyDetail">;
export type TenancySummary = Api<"TenancySummary">;
export type Activity = Api<"TenancyActivityView">;
export type CreatedInvite = Api<"TenancyCreatedInvite">;
export type InvitePreview = Api<"TenancyInvitePreview">;
export type AcceptedInvite = Api<"TenancyAcceptedInvite">;
