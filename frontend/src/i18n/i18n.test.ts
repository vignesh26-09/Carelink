import { describe, expect, it } from "vitest";
import en from "./en.json";
import ta from "./ta.json";
import i18n, { changeLanguage } from "./index";
import { formatCurrency, formatDate, formatNumber } from "../lib/format";

function flattenKeys(obj: Record<string, unknown>, prefix = ""): string[] {
  return Object.entries(obj).flatMap(([key, value]) => {
    const path = prefix ? `${prefix}.${key}` : key;
    return value && typeof value === "object"
      ? flattenKeys(value as Record<string, unknown>, path)
      : [path];
  });
}

function flattenValues(obj: Record<string, unknown>): string[] {
  return Object.values(obj).flatMap((value) =>
    value && typeof value === "object"
      ? flattenValues(value as Record<string, unknown>)
      : [String(value)],
  );
}

describe("i18n resources and locale formatting", () => {
  it("keeps English and Tamil translation keys in parity", () => {
    expect(flattenKeys(ta).sort()).toEqual(flattenKeys(en).sort());
  });

  it("contains no empty or corrupted placeholder punctuation", () => {
    for (const value of [...flattenValues(en), ...flattenValues(ta)]) {
      expect(value.trim().length).toBeGreaterThan(0);
      expect(value).not.toMatch(/\b(You\?re|account\?|CareLink\?)\b/);
    }
  });

  it("updates document lang and formats INR/numbers/dates by locale", async () => {
    await changeLanguage("ta");
    expect(i18n.language).toBe("ta");
    expect(document.documentElement.lang).toBe("ta");
    expect(formatCurrency(1250, "INR", "ta")).toContain("1,250");
    expect(formatNumber(12345, "ta")).toContain("12,345");
    expect(formatDate("2027-01-07T03:30:00Z", { dateStyle: "medium" }, "ta")).toBeTruthy();

    await changeLanguage("en");
    expect(document.documentElement.lang).toBe("en");
    expect(formatCurrency(1250, "INR", "en")).toContain("₹");
  });
});
