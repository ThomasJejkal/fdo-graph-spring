import { describe, expect, it } from "vitest";
import { cardFacts, fdoLinks, formatDay, hasLinks, hueOf, kindLabel, licenseName } from "./card";
import type { FdoAttribute, FdoSummary } from "./schemas";

const attr = (infoType: string, infoTypeName: string | null, value: string, extra: Partial<FdoAttribute> = {}): FdoAttribute => ({
  infoType,
  infoTypeName,
  value,
  valueName: null,
  fdo: false,
  ...extra,
});

describe("card", () => {
  it("shows a date as day, month and year", () => {
    expect(formatDay("2023-01-10T00:00:00")).toBe("10 Jan 2023");
    expect(formatDay("2024-12-03")).toBe("3 Dec 2024");
    expect(formatDay("not a date")).toBeUndefined();
    expect(formatDay("2024-13-03")).toBeUndefined();
  });

  it("names well-known licenses shortly", () => {
    expect(licenseName("https://creativecommons.org/licenses/by-nc/4.0/")).toBe("CC BY NC 4.0");
    expect(licenseName("https://creativecommons.org/publicdomain/zero/1.0/")).toBe("CC0");
    expect(licenseName("https://spdx.org/licenses/Apache-2.0")).toBe("Apache-2.0");
    expect(licenseName("https://opensource.org/licenses/MIT")).toBe("MIT");
    expect(licenseName("All rights reserved")).toBe("All rights reserved");
  });

  it("gives equal values the same hue, in range", () => {
    expect(hueOf("Dataset")).toBe(hueOf("Dataset"));
    expect(hueOf("Dataset")).not.toBe(hueOf("Software"));
    for (const word of ["a", "Dataset", "21.T11148/x", ""]) {
      expect(hueOf(word)).toBeGreaterThanOrEqual(0);
      expect(hueOf(word)).toBeLessThan(360);
    }
  });

  it("shortens a URL to its last part for the badge", () => {
    expect(kindLabel("https://example.org/types/Dataset")).toBe("Dataset");
    expect(kindLabel("Dataset")).toBe("Dataset");
  });

  it("picks the facts of a card by the name of the info type, whatever the registry", () => {
    const fdo: FdoSummary = {
      pid: "21.T/1",
      title: "A dataset",
      referencedBy: 0,
      attributes: [
        attr("21.T11148/contact", "contact", "https://orcid.org/0000-0001", { valueName: "Joshua Heck" }),
        attr("21.T11148/license", null, "https://creativecommons.org/licenses/by/4.0/"),
        attr("21.T11148/dateCreated", "dateCreated", "2023-01-10T08:30:00"),
        attr("21.T11969/resourceType", "resourceType", "Dataset"),
        attr("21.T11148/hasMetadata", "hasMetadata", "21.T/2", { fdo: true }),
      ],
    };
    expect(cardFacts(fdo)).toEqual({
      title: "A dataset",
      contact: "Joshua Heck",
      license: "CC BY 4.0",
      date: "10 Jan 2023",
      kind: "Dataset",
      attributes: 5,
    });
  });

  it("leaves out what an FDO does not have", () => {
    const facts = cardFacts({ pid: "21.T/1", title: "Bare", referencedBy: 0, attributes: [attr("x/y", "other", "z")] });
    expect(facts).toEqual({ title: "Bare", attributes: 1 });
  });

  it("does not take a link to another FDO for a contact", () => {
    const facts = cardFacts({
      pid: "21.T/1",
      title: "t",
      referencedBy: 0,
      attributes: [attr("21.T/contact", "contact", "21.T/2", { fdo: true })],
    });
    expect(facts.contact).toBeUndefined();
  });

  it("counts the FDOs one points at once each, and the ones pointing at it", () => {
    const fdo: FdoSummary = {
      pid: "21.T/1",
      title: "t",
      referencedBy: 2,
      attributes: [
        attr("21.T/meta", "hasMetadata", "21.T/2", { fdo: true }),
        attr("21.T/part", "isPartOf", "21.T/2", { fdo: true }),
        attr("21.T/part", "isPartOf", "21.T/3", { fdo: true }),
        attr("21.T/name", "name", "t"),
      ],
    };
    expect(fdoLinks(fdo)).toEqual({ references: 2, referencedBy: 2 });
    expect(hasLinks(fdoLinks(fdo))).toBe(true);
  });

  it("sees an FDO with no link in either direction as unlinked", () => {
    const fdo: FdoSummary = { pid: "21.T/1", title: "t", referencedBy: 0, attributes: [attr("21.T/name", "name", "t")] };
    expect(hasLinks(fdoLinks(fdo))).toBe(false);
    expect(hasLinks(fdoLinks({ ...fdo, referencedBy: 1 }))).toBe(true);
  });
});
