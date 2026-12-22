import type { ItemCategory, Layout, PropertyType, RoomType, TenancyRole, TenancyStatus } from "./types";

export const ROLE_LABEL: Record<TenancyRole, string> = { LANDLORD: "Landlord", TENANT: "Tenant" };

export const STATUS_LABEL: Record<TenancyStatus, string> = {
  DRAFT: "Waiting for the other side",
  PENDING_CONFIRMATION: "Awaiting confirmation",
  ACTIVE: "Active",
  CANCELLED: "Cancelled",
  ENDED: "Ended",
};

export const STATUS_TONE: Record<TenancyStatus, "info" | "warning" | "success" | "neutral"> = {
  DRAFT: "info",
  PENDING_CONFIRMATION: "warning",
  ACTIVE: "success",
  CANCELLED: "neutral",
  ENDED: "neutral",
};

export const PROPERTY_TYPES: Array<[PropertyType, string]> = [
  ["APARTMENT", "Apartment / flat"],
  ["INDEPENDENT_HOUSE", "Independent house"],
  ["BUILDER_FLOOR", "Builder floor"],
  ["PG_ROOM", "PG / single room"],
  ["OTHER", "Other"],
];

export const LAYOUTS: Array<[Layout, string, string]> = [
  ["RK_1", "1 RK", "Room, kitchen, bathroom"],
  ["BHK_1", "1 BHK", "1 bedroom + living"],
  ["BHK_2", "2 BHK", "2 bedrooms + living"],
  ["BHK_3", "3 BHK", "3 bedrooms + living"],
  ["BHK_4", "4 BHK", "4 bedrooms + living"],
  ["EMPTY", "Custom", "Start with no rooms"],
];

export const ROOM_TYPES: Array<[RoomType, string]> = [
  ["BEDROOM", "Bedroom"],
  ["LIVING", "Living room"],
  ["KITCHEN", "Kitchen"],
  ["BATHROOM", "Bathroom"],
  ["BALCONY", "Balcony"],
  ["DINING", "Dining"],
  ["STUDY", "Study"],
  ["UTILITY", "Utility"],
  ["GENERAL", "Entrance, meters and keys"],
  ["OTHER", "Other"],
];

export const ITEM_CATEGORIES: Array<[ItemCategory, string]> = [
  ["WALLS", "Walls"],
  ["FLOOR", "Floor"],
  ["CEILING", "Ceiling"],
  ["DOOR", "Door"],
  ["WINDOW", "Window"],
  ["ELECTRICAL", "Electrical"],
  ["PLUMBING", "Plumbing"],
  ["FIXTURE", "Fixture"],
  ["FURNITURE", "Furniture"],
  ["APPLIANCE", "Appliance"],
  ["METER", "Meter"],
  ["KEYS", "Keys"],
  ["OTHER", "Other"],
];

export const ITEM_CATEGORY_LABEL = Object.fromEntries(ITEM_CATEGORIES) as Record<ItemCategory, string>;
export const ROOM_TYPE_LABEL = Object.fromEntries(ROOM_TYPES) as Record<RoomType, string>;
export const PROPERTY_TYPE_LABEL = Object.fromEntries(PROPERTY_TYPES) as Record<PropertyType, string>;

export const INDIAN_STATES = [
  "Andhra Pradesh",
  "Arunachal Pradesh",
  "Assam",
  "Bihar",
  "Chhattisgarh",
  "Goa",
  "Gujarat",
  "Haryana",
  "Himachal Pradesh",
  "Jharkhand",
  "Karnataka",
  "Kerala",
  "Madhya Pradesh",
  "Maharashtra",
  "Manipur",
  "Meghalaya",
  "Mizoram",
  "Nagaland",
  "Odisha",
  "Punjab",
  "Rajasthan",
  "Sikkim",
  "Tamil Nadu",
  "Telangana",
  "Tripura",
  "Uttar Pradesh",
  "Uttarakhand",
  "West Bengal",
  "Andaman and Nicobar Islands",
  "Chandigarh",
  "Dadra and Nagar Haveli and Daman and Diu",
  "Delhi",
  "Jammu and Kashmir",
  "Ladakh",
  "Lakshadweep",
  "Puducherry",
];
