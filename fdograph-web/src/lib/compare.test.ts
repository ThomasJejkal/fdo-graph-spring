import { describe, expect, it } from "vitest";
import { compare, comparisonGraph, fdoNote, sharedByType } from "@/lib/compare";
import type { FdoSummary } from "@/lib/schemas";

const attr = (infoType: string, value: string, name: string | null = null) => ({
  infoType,
  infoTypeName: name ?? infoType,
  value,
  valueName: null,
  fdo: false,
});
const fdo = (pid: string, ...attributes: ReturnType<typeof attr>[]): FdoSummary => ({
  pid,
  title: pid,
  attributes,
  referencedBy: 0,
});

const a = fdo("a", attr("license", "CC0"), attr("type", "Dataset"), attr("creator", "Ann"), attr("note", "x"));
const b = fdo("b", attr("license", "CC0"), attr("type", "Software"), attr("creator", "Bob"));
const c = fdo("c", attr("license", "CC0"), attr("type", "Dataset"), attr("creator", "Bob"));

describe("compare", () => {
  const result = compare([a, b, c]);

  it("puts what all FDOs have, with the same value, into the shared part", () => {
    expect(result.shared.map((s) => `${s.infoType}=${s.value}`)).toEqual(["license=CC0"]);
  });

  it("lists the values of an info type all FDOs have but not alike, with who has them", () => {
    expect(result.differing.map((t) => t.infoType)).toEqual(["creator", "type"]);
    const type = result.differing.find((t) => t.infoType === "type")!;
    expect(type.values.map((v) => [v.value, v.fdos])).toEqual([
      ["Dataset", [1, 3]],
      ["Software", [2]],
    ]);
  });

  it("keeps an info type only some FDOs have apart, telling which", () => {
    expect(result.partial).toHaveLength(1);
    expect(result.partial[0]!.infoType).toBe("note");
    expect(result.partial[0]!.values[0]!.fdos).toEqual([1]);
  });

  it("does not list a value shared by all again in an info type that differs", () => {
    const r = compare([fdo("a", attr("t", "x"), attr("t", "y")), fdo("b", attr("t", "x"))]);
    expect(r.shared.map((s) => s.value)).toEqual(["x"]);
    expect(r.differing[0]!.values.map((v) => v.value)).toEqual(["y"]);
  });

  it("counts a value once per FDO, even if an FDO repeats it", () => {
    const r = compare([fdo("a", attr("t", "x"), attr("t", "x")), fdo("b", attr("t", "y"))]);
    expect(r.differing[0]!.values.find((v) => v.value === "x")!.fdos).toEqual([1]);
  });
});

describe("comparison graph", () => {
  const { nodes, edges } = comparisonGraph(compare([a, b, c]), 3);

  it("has a central node with the shared pairs and one node per info type that differs or is partial", () => {
    expect(nodes.map((n) => n.id)).toEqual(["center", "differing:creator", "differing:type", "partial:note"]);
    expect(nodes[0]!.rows!.map((r) => r.text)).toEqual(["1 shared value, listed above"]);
  });

  it("tells for each value in how many FDOs it occurs", () => {
    expect(nodes.find((n) => n.id === "differing:type")!.rows!.map((r) => [r.text, r.note])).toEqual([
      ["Dataset", "×2"],
      ["Software", "×1"],
    ]);
  });

  it("draws the partial info types detached with a dashed edge, naming the FDOs", () => {
    const edge = edges.find((e) => e.target === "partial:note")!;
    expect(edge.dashed).toBe(true);
    expect(edge.source).toBe("center");
    expect(nodes.find((n) => n.id === "partial:note")!.rows![0]!.note).toBe("#1");
  });

  it("says so when nothing is shared", () => {
    const graph = comparisonGraph(compare([fdo("a", attr("t", "x")), fdo("b", attr("t", "y"))]), 2);
    expect(graph.nodes[0]!.rows![0]!.text).toMatch(/No attribute/);
  });
});

describe("fdoNote", () => {
  it("shortens a long list of FDOs", () => {
    expect(fdoNote([1, 3])).toBe("#1, #3");
    expect(fdoNote([1, 2, 3, 4, 5, 6])).toBe("#1, #2, #3, #4 +2");
  });
});

describe("sharedByType", () => {
  it("groups the shared values by info type and keeps the attribute for rendering", () => {
    const x = fdo("a", attr("keyword", "x", "Keyword"), attr("keyword", "y", "Keyword"), attr("license", "CC0", "License"));
    const y = fdo("b", attr("keyword", "x", "Keyword"), attr("keyword", "y", "Keyword"), attr("license", "CC0", "License"));
    const rows = sharedByType(compare([x, y]).shared);
    expect(rows.map((r) => [r.name, r.attributes.map((a) => a.value)])).toEqual([
      ["Keyword", ["x", "y"]],
      ["License", ["CC0"]],
    ]);
  });
});
