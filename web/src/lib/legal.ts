/**
 * The terms and privacy notice in force. Must match `Terms.CURRENT_VERSION` in the API: accepting sends this
 * version, and the API refuses any other. Change the pages, this and the API constant together.
 */
export const TERMS_VERSION = "2026-12";
export const TERMS_EFFECTIVE = "22 December 2026";

/** Where people send privacy requests and grievances. Set per deployment. */
export const PRIVACY_CONTACT = process.env.NEXT_PUBLIC_PRIVACY_CONTACT ?? "privacy@rentora.example";
