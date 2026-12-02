import { describe, expect, it } from "vitest";
import { ago, formatCompact, formatCount, isUrl, label, orcidShort, percent, plural, shorten } from "./format";

describe("format", () => {
  it("marks a capped count with a plus", () => {
    expect(formatCount(100000, false)).toBe("100,000+");
    expect(formatCount(1234, true)).toBe("1,234");
  });

  it("compacts only large numbers", () => {
    expect(formatCompact(9999)).toBe("9,999");
    expect(formatCompact(40213)).toBe("40.2K");
  });

  it("computes percentages without dividing by zero", () => {
    expect(percent(1, 3)).toBe(33);
    expect(percent(5, 0)).toBe(0);
  });

  it("pluralizes", () => {
    expect(plural(1, "FDO")).toBe("FDO");
    expect(plural(2, "FDO")).toBe("FDOs");
    expect(plural(2, "person", "people")).toBe("people");
  });

  it("shortens with an ellipsis", () => {
    expect(shorten("abcdef", 4)).toBe("abc…");
    expect(shorten("abc", 4)).toBe("abc");
  });

  it("recognizes URLs", () => {
    expect(isUrl("https://orcid.org/x")).toBe(true);
    expect(isUrl("21.T11148/x")).toBe(false);
  });

  it("falls back to the identifier for a blank label", () => {
    expect(label(null, "id")).toBe("id");
    expect(label("  ", "id")).toBe("id");
    expect(label("Name", "id")).toBe("Name");
  });

  it("strips the registry from ORCID and ROR IDs", () => {
    expect(orcidShort("https://orcid.org/0000-0001-8895-1289")).toBe("0000-0001-8895-1289");
    expect(orcidShort("https://ror.org/04xfq0f34")).toBe("04xfq0f34");
    expect(orcidShort("other")).toBe("other");
  });

  it("describes elapsed time", () => {
    const now = Date.parse("2026-01-01T12:00:00Z");
    expect(ago("2026-01-01T11:59:50Z", now)).toBe("just now");
    expect(ago("2026-01-01T11:50:00Z", now)).toBe("10 min ago");
    expect(ago("2025-12-30T12:00:00Z", now)).toBe("2 d ago");
  });
});
