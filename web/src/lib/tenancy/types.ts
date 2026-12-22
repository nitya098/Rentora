export type TenancyStatus = "DRAFT" | "PENDING_CONFIRMATION" | "ACTIVE" | "CANCELLED" | "ENDED";
export type TenancyRole = "LANDLORD" | "TENANT";
export type PropertyType = "APARTMENT" | "INDEPENDENT_HOUSE" | "BUILDER_FLOOR" | "PG_ROOM" | "OTHER";
export type RoomType =
  | "GENERAL"
  | "LIVING"
  | "BEDROOM"
  | "KITCHEN"
  | "BATHROOM"
  | "BALCONY"
  | "DINING"
  | "STUDY"
  | "UTILITY"
  | "OTHER";
export type ItemCategory =
  | "WALLS"
  | "FLOOR"
  | "CEILING"
  | "DOOR"
  | "WINDOW"
  | "ELECTRICAL"
  | "PLUMBING"
  | "FIXTURE"
  | "FURNITURE"
  | "APPLIANCE"
  | "METER"
  | "KEYS"
  | "OTHER";
export type Layout = "RK_1" | "BHK_1" | "BHK_2" | "BHK_3" | "BHK_4" | "EMPTY";

export type PropertyInput = {
  nickname: string;
  addressLine1: string;
  addressLine2: string | null;
  locality: string | null;
  city: string;
  state: string;
  pincode: string;
  propertyType: PropertyType;
};

export type Property = PropertyInput & { id: string };

export type Terms = {
  monthlyRentPaise: number;
  securityDepositPaise: number;
  rentDueDay: number;
  startDate: string;
  endDate: string | null;
  noticePeriodDays: number;
};

export type Member = {
  userId: string;
  displayName: string;
  email: string | null;
  role: TenancyRole;
  confirmedCurrentVersion: boolean;
  confirmedAt: string | null;
  isMe: boolean;
};

export type Item = { id: string; name: string; category: ItemCategory; quantity: number };
export type Room = { id: string; name: string; roomType: RoomType; items: Item[] };
export type Invite = { id: string; role: TenancyRole; email: string | null; createdAt: string; expiresAt: string };

export type TenancyDetail = {
  id: string;
  status: TenancyStatus;
  myRole: TenancyRole;
  termsVersion: number;
  iHaveConfirmed: boolean;
  editable: boolean;
  property: Property;
  terms: Terms;
  members: Member[];
  pendingInvites: Invite[];
  rooms: Room[];
  createdAt: string;
  activatedAt: string | null;
};

export type TenancySummary = {
  id: string;
  status: TenancyStatus;
  myRole: TenancyRole;
  propertyNickname: string;
  city: string;
  monthlyRentPaise: number;
  startDate: string;
  otherMembers: string[];
  needsMyConfirmation: boolean;
};

export type Activity = { id: string; action: string; summary: string; actorName: string; createdAt: string };

export type CreatedInvite = {
  id: string;
  role: TenancyRole;
  email: string | null;
  token: string;
  expiresAt: string;
  emailed: boolean;
};

export type InvitePreview = {
  propertyNickname: string;
  city: string;
  role: TenancyRole;
  invitedBy: string;
  monthlyRentPaise: number;
  securityDepositPaise: number;
  startDate: string;
  restrictedToEmail: boolean;
  expiresAt: string;
};
