import { describe, expect, it } from "vitest";
import { layout } from "@/components/GraphView";

const node = (id: string) => ({ id, label: id, kind: "fdo" });

describe("graph layout", () => {
  it("places every node, and no two on the same spot", () => {
    const nodes = ["a", "b", "c", "d", "e"].map(node);
    const edges = [
      { source: "a", target: "b" },
      { source: "a", target: "c" },
      { source: "b", target: "d" },
      { source: "c", target: "d" },
    ];
    const positions = layout(nodes, edges);
    expect(positions.size).toBe(5);
    const spots = new Set([...positions.values()].map((p) => `${p.x}|${p.y}`));
    expect(spots.size).toBe(5);
  });

  it("lets edges point one way: a parent is above its children", () => {
    const positions = layout([node("a"), node("b")], [{ source: "a", target: "b" }]);
    expect(positions.get("a")!.y).toBeLessThan(positions.get("b")!.y);
    const across = layout([node("a"), node("b")], [{ source: "a", target: "b" }], "LR");
    expect(across.get("a")!.x).toBeLessThan(across.get("b")!.x);
  });

  it("survives cycles, loops, repeated edges and edges to unknown nodes", () => {
    const positions = layout(
      [node("a"), node("b")],
      [
        { source: "a", target: "b" },
        { source: "b", target: "a" },
        { source: "a", target: "a" },
        { source: "a", target: "b" },
        { source: "a", target: "ghost" },
      ],
    );
    expect(positions.size).toBe(2);
  });

  it("keeps nodes apart so they cannot overlap", () => {
    const nodes = Array.from({ length: 12 }, (_, i) => node(`n${i}`));
    const edges = nodes.slice(1).map((n) => ({ source: "n0", target: n.id }));
    const positions = [...layout(nodes, edges).values()];
    for (let i = 0; i < positions.length; i++) {
      for (let j = i + 1; j < positions.length; j++) {
        const dx = Math.abs(positions[i]!.x - positions[j]!.x);
        const dy = Math.abs(positions[i]!.y - positions[j]!.y);
        expect(dx >= 60 || dy >= 30).toBe(true);
      }
    }
  });
});
