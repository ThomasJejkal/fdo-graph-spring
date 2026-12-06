import { describe, expect, it } from "vitest";
import { MAX_FAVORITES, addFavorites, parseFavorites, removeFavorites } from "@/lib/favoritesStore";

describe("parseFavorites", () => {
  it("reads a stored list", () => {
    expect(parseFavorites('["a","b"]')).toEqual(["a", "b"]);
  });

  it("ignores what is not a list of PIDs", () => {
    expect(parseFavorites(null)).toEqual([]);
    expect(parseFavorites("not json")).toEqual([]);
    expect(parseFavorites('{"a":1}')).toEqual([]);
    expect(parseFavorites('["a",1,null,"","b"]')).toEqual(["a", "b"]);
  });

  it("drops repeated PIDs and keeps no more than the limit", () => {
    expect(parseFavorites('["a","b","a"]')).toEqual(["a", "b"]);
    const many = JSON.stringify(Array.from({ length: MAX_FAVORITES + 5 }, (_, i) => `p${i}`));
    expect(parseFavorites(many)).toHaveLength(MAX_FAVORITES);
  });
});

describe("addFavorites", () => {
  it("puts new favorites in front, in the order given", () => {
    const r = addFavorites(["old"], ["x", "y"]);
    expect(r.list).toEqual(["x", "y", "old"]);
    expect(r).toMatchObject({ added: 2, already: 0, rejected: 0 });
  });

  it("counts the ones that were favorites already, and does not move them", () => {
    const r = addFavorites(["a", "b"], ["b", "c", "c"]);
    expect(r.list).toEqual(["c", "a", "b"]);
    expect(r).toMatchObject({ added: 1, already: 1, rejected: 0 });
  });

  it("stops at the limit and tells how many did not fit", () => {
    const r = addFavorites(["a", "b"], ["c", "d", "e"], 3);
    expect(r.list).toEqual(["c", "a", "b"]);
    expect(r).toMatchObject({ added: 1, already: 0, rejected: 2 });
  });
});

describe("removeFavorites", () => {
  it("removes the given ones", () => {
    expect(removeFavorites(["a", "b", "c"], ["b", "x"])).toEqual(["a", "c"]);
  });
});
