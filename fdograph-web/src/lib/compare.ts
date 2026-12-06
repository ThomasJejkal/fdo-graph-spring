import type { VizEdge, VizNode, VizRow } from "@/components/GraphView";
import { label } from "./format";
import type { FdoAttribute, FdoSummary } from "./schemas";

/** The most FDOs that are compared at once; more would make the graph unreadable. */
export const MAX_COMPARE = 10;
const MAX_VALUE_ROWS = 15;

/** A value of an info type, with the FDOs (by their number, starting at 1) that have it. */
export interface CompareValue {
  value: string;
  text: string;
  /** One of the attributes that has the value, to show it like the details page does. */
  attribute: FdoAttribute;
  fdos: number[];
}

export interface CompareType {
  infoType: string;
  name: string;
  values: CompareValue[];
}

export interface Comparison {
  /** Info type and value that every one of the FDOs has. */
  shared: { infoType: string; name: string; value: string; text: string; attribute: FdoAttribute }[];
  /** Info types every FDO has, but with values that are not the same for all of them. */
  differing: CompareType[];
  /** Info types only some of the FDOs have. */
  partial: CompareType[];
}

/**
 * Sets the attributes of FDOs side by side. A pair of info type and value that all FDOs have is shared. An info
 * type that all FDOs have, but not with one value, differs; a shared value of such a type is not listed again.
 * An info type that some FDOs lack at all is partial, and tells which FDOs have it.
 */
export function compare(fdos: FdoSummary[]): Comparison {
  const types = new Map<string, { name: string; holders: Set<number>; values: Map<string, CompareValue> }>();
  fdos.forEach((fdo, index) => {
    const number = index + 1;
    for (const a of fdo.attributes) {
      let type = types.get(a.infoType);
      if (!type) {
        type = { name: label(a.infoTypeName, a.infoType), holders: new Set(), values: new Map() };
        types.set(a.infoType, type);
      }
      type.holders.add(number);
      const value = type.values.get(a.value) ?? { value: a.value, text: a.valueName ?? a.value, attribute: a, fdos: [] };
      if (!value.fdos.includes(number)) value.fdos.push(number);
      type.values.set(a.value, value);
    }
  });

  const result: Comparison = { shared: [], differing: [], partial: [] };
  const byName = [...types.entries()].sort(([, a], [, b]) => a.name.localeCompare(b.name, "en"));
  for (const [infoType, type] of byName) {
    const all = type.holders.size === fdos.length;
    const rest: CompareValue[] = [];
    for (const value of type.values.values()) {
      if (value.fdos.length === fdos.length) {
        result.shared.push({
          infoType,
          name: type.name,
          value: value.value,
          text: value.text,
          attribute: value.attribute,
        });
      } else {
        rest.push(value);
      }
    }
    if (rest.length === 0) continue;
    if (all) {
      rest.sort((a, b) => b.fdos.length - a.fdos.length || a.text.localeCompare(b.text, "en"));
      result.differing.push({ infoType, name: type.name, values: rest });
    } else {
      rest.sort((a, b) => a.fdos[0]! - b.fdos[0]! || a.text.localeCompare(b.text, "en"));
      result.partial.push({ infoType, name: type.name, values: rest });
    }
  }
  return result;
}

/** The shared pairs grouped by info type, each with the attributes that carry the shared values. */
export function sharedByType(shared: Comparison["shared"]): { infoType: string; name: string; attributes: FdoAttribute[] }[] {
  const types = new Map<string, { infoType: string; name: string; attributes: FdoAttribute[] }>();
  for (const s of shared) {
    const type = types.get(s.infoType) ?? { infoType: s.infoType, name: s.name, attributes: [] };
    type.attributes.push(s.attribute);
    types.set(s.infoType, type);
  }
  return [...types.values()];
}

/** "#1, #3", or the first few and how many more. */
export function fdoNote(fdos: number[]): string {
  const shown = fdos
    .slice(0, 4)
    .map((n) => `#${n}`)
    .join(", ");
  return fdos.length > 4 ? `${shown} +${fdos.length - 4}` : shown;
}

function capped(rows: VizRow[], max: number): VizRow[] {
  return rows.length <= max ? rows : [...rows.slice(0, max), { text: `… and ${rows.length - max} more` }];
}

/**
 * The comparison as a graph: the central node stands for what is shared (the page lists it as rows); an info type with different values points at a
 * node that lists the values and in how many FDOs each occurs; an info type only some FDOs have hangs off the
 * center by a dashed edge and tells which FDOs have which value.
 */
export function comparisonGraph(comparison: Comparison, count: number): { nodes: VizNode[]; edges: VizEdge[] } {
  const nodes: VizNode[] = [
    {
      id: "center",
      kind: "center",
      label: `Shared by all ${count} FDOs`,
      rows: [
        {
          text:
            comparison.shared.length === 0
              ? "No attribute has the same value in all of them"
              : `${comparison.shared.length} shared ${comparison.shared.length === 1 ? "value" : "values"}, listed above`,
        },
      ],
    },
  ];
  const edges: VizEdge[] = [];
  for (const type of comparison.differing) {
    const id = `differing:${type.infoType}`;
    nodes.push({
      id,
      kind: "values",
      label: type.name,
      rows: capped(
        type.values.map((v) => ({ text: v.text, note: `×${v.fdos.length}`, title: `${v.value}, in ${fdoNote(v.fdos)}` })),
        MAX_VALUE_ROWS,
      ),
    });
    edges.push({ source: "center", target: id, label: "differs" });
  }
  for (const type of comparison.partial) {
    const id = `partial:${type.infoType}`;
    nodes.push({
      id,
      kind: "partial",
      label: type.name,
      rows: capped(
        type.values.map((v) => ({ text: v.text, note: fdoNote(v.fdos), title: `${v.value}, in ${fdoNote(v.fdos)}` })),
        MAX_VALUE_ROWS,
      ),
    });
    edges.push({ source: "center", target: id, label: "only some", dashed: true });
  }
  return { nodes, edges };
}
