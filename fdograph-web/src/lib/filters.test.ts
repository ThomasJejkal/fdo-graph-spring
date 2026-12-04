import { describe, expect, it } from "vitest";
import {
  addType,
  addValue,
  dropExactValue,
  hasExactValue,
  isTypeOnly,
  parseFilters,
  removeFilter,
  removeValue,
  serializeFilters,
} from "./filters";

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
    expect(parseFilters(JSON.stringify([{ infoType: null, values: [], exact: true }]))).toEqual([]);
    expect(parseFilters(JSON.stringify([{ infoType: "a", values: ["x"] }]))).toEqual([]);
  });

  it("keeps a condition that only names an info type", () => {
    const filters = addType([], "21.T/license");
    expect(filters).toEqual([{ infoType: "21.T/license", values: [], exact: false }]);
    expect(isTypeOnly(filters[0]!)).toBe(true);
    expect(parseFilters(serializeFilters(filters))).toEqual(filters);
  });

  it("asks for an info type only once", () => {
    const filters = addType([], "t");
    expect(addType(filters, "t")).toBe(filters);
    expect(addType(filters, "u")).toHaveLength(2);
  });

  it("does not add values to a condition that wants the type alone", () => {
    const filters = addValue(addType([], "t"), "t", "a", false);
    expect(filters).toEqual([
      { infoType: "t", values: [], exact: false },
      { infoType: "t", values: ["a"], exact: false },
    ]);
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

  it("removes a whole condition", () => {
    const filters = addValue(addType([], "t"), "u", "a", true);
    expect(removeFilter(filters, 0)).toEqual([{ infoType: "u", values: ["a"], exact: true }]);
  });

  it("tells and toggles the exact values a facet picked", () => {
    const filters = addValue(addValue([], "t", "a", true), "t", "b", false);
    expect(hasExactValue(filters, "t", "a")).toBe(true);
    // "b" is a contains condition, so it is not the same as picking the value
    expect(hasExactValue(filters, "t", "b")).toBe(false);
    expect(dropExactValue(filters, "t", "a")).toEqual([{ infoType: "t", values: ["b"], exact: false }]);
    expect(dropExactValue(filters, "t", "zzz")).toBe(filters);
  });
});
