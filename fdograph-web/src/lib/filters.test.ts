import { describe, expect, it } from "vitest";
import { addValue, parseFilters, removeValue, serializeFilters } from "./filters";

describe("filters", () => {
  it("round-trips through the URL form", () => {
    const filters = addValue([], "21.T/license", "MIT", true);
    expect(parseFilters(serializeFilters(filters))).toEqual(filters);
  });

  it("serializes no filters as an empty parameter", () => {
    expect(serializeFilters([])).toBe("");
  });

  it("drops malformed or empty filters instead of throwing", () => {
    expect(parseFilters("")).toEqual([]);
    expect(parseFilters("{not json")).toEqual([]);
    expect(parseFilters(JSON.stringify([{ infoType: "a", values: [], exact: true }]))).toEqual([]);
    expect(parseFilters(JSON.stringify([{ infoType: "a", values: ["x"] }]))).toEqual([]);
  });

  it("adds values of the same type and exactness as alternatives", () => {
    let filters = addValue([], "t", "a", true);
    filters = addValue(filters, "t", "b", true);
    expect(filters).toEqual([{ infoType: "t", values: ["a", "b"], exact: true }]);
  });

  it("keeps exact and contains conditions apart", () => {
    let filters = addValue([], "t", "a", true);
    filters = addValue(filters, "t", "a", false);
    expect(filters).toHaveLength(2);
  });

  it("ignores a value that is already there", () => {
    const filters = addValue([], null, "word", false);
    expect(addValue(filters, null, "word", false)).toBe(filters);
  });

  it("removes a value and the condition once it is empty", () => {
    let filters = addValue(addValue([], "t", "a", true), "t", "b", true);
    filters = removeValue(filters, 0, "a");
    expect(filters).toEqual([{ infoType: "t", values: ["b"], exact: true }]);
    expect(removeValue(filters, 0, "b")).toEqual([]);
  });
});
