import { describe, expect, it } from "vitest";
import { displayCode, normalizeCode, sha256Hex } from "./verify";

describe("verification codes", () => {
  it("accepts codes the way people type them", () => {
    expect(normalizeCode("abcd-efgh-o1il")).toBe("ABCDEFGH0111");
    expect(normalizeCode(" 7K3M QX2P 9RTD ")).toBe("7K3MQX2P9RTD");
    expect(normalizeCode("7K3M-QX2P-9RT")).toBeNull();
    expect(normalizeCode("7K3M-QX2P-9RTU")).toBeNull();
    expect(displayCode("7K3MQX2P9RTD")).toBe("7K3M-QX2P-9RTD");
  });

  it("fingerprints a file like the server does (SHA-256, hex)", async () => {
    const blob = new Blob(["abc"]);
    expect(await sha256Hex(blob)).toBe("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  });
});
