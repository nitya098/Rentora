/** Mirrors VerifyController.java. */
export type VerifiedDocument = {
  code: string;
  kind: string;
  title: string;
  issuedAt: string;
  city: string;
  pages: number;
  sizeBytes: number;
  sha256: string;
};

const ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

/** Same forgiving rules as the API: any case, dashes or spaces, O for 0, I or L for 1. Null if it can't be a code. */
export function normalizeCode(input: string): string | null {
  const code = input.toUpperCase().replace(/[\s-]/g, "").replace(/O/g, "0").replace(/[IL]/g, "1");
  return code.length === 12 && [...code].every((c) => ALPHABET.includes(c)) ? code : null;
}

export function displayCode(code: string): string {
  return `${code.slice(0, 4)}-${code.slice(4, 8)}-${code.slice(8)}`;
}

/** SHA-256 of a file, computed in the browser: the file is never uploaded. */
export async function sha256Hex(file: Blob): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", await file.arrayBuffer());
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
