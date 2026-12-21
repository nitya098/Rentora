import { describe, expect, it } from "vitest";
import { formatDate, formatPaise, ordinal, paiseToRupeesInput, parseRupeesToPaise } from "./format";

describe("money helpers", () => {
  it("formats paise with Indian grouping", () => {
    expect(formatPaise(2_500_000)).toBe("₹25,000");
    expect(formatPaise(10_000_000)).toBe("₹1,00,000");
    expect(formatPaise(123_456)).toBe("₹1,234.56");
  });

  it.each([
    ["25000", 2_500_000],
    ["25,000", 2_500_000],
    ["₹ 1,00,000", 10_000_000],
    ["99.5", 9_950],
    ["0", 0],
  ])("parses %s as %d paise", (input, paise) => {
    expect(parseRupeesToPaise(input)).toBe(paise);
  });

  it.each(["", "abc", "-5", "1.234", "1e5"])("rejects %s", (input) => {
    expect(parseRupeesToPaise(input)).toBeNull();
  });

  it("round-trips paise through the input format", () => {
    expect(paiseToRupeesInput(2_500_000)).toBe("25000");
    expect(parseRupeesToPaise(paiseToRupeesInput(9_950))).toBe(9_950);
  });
});

describe("date helpers", () => {
  it("formats plain dates without timezone drift", () => {
    expect(formatDate("2027-01-01")).toBe("1 Jan 2027");
  });

  it("adds English ordinals", () => {
    expect([1, 2, 3, 4, 11, 12, 13, 21, 22, 28].map(ordinal)).toEqual([
      "1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "28th",
    ]);
  });
});
