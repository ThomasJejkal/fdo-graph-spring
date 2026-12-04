"use client";

import dagre from "@dagrejs/dagre";
import {
  Background,
  Controls,
  Handle,
  MarkerType,
  Position,
  ReactFlow,
  useNodesState,
  type Edge,
  type Node,
  type NodeProps,
} from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import { ArrowDown, ArrowRight, Shuffle } from "lucide-react";
import { useMemo, useState } from "react";
import clsx from "clsx";
import { shorten } from "@/lib/format";
import { useTheme } from "@/lib/theme";

export interface VizNode {
  id: string;
  label: string;
  /** Decides the color; "center" is highlighted. */
  kind: string;
  /** Scales the node, e.g., the number of FDOs using an info type. */
  weight?: number;
  /** Makes the node a box with the label as its title and one line per row. */
  rows?: VizRow[];
}

export interface VizRow {
  text: string;
  /** Shown at the right end of the line, e.g., a count. */
  note?: string;
  /** Shown on hover, instead of the text. */
  title?: string;
}

export interface VizEdge {
  source: string;
  target: string;
  label?: string | null;
  dashed?: boolean;
}

type Direction = "TB" | "LR";

const COLORS: Record<string, string> = {
  center: "border-brand-600 bg-brand-600 text-white dark:text-surface",
  "info-type": "border-teal-300 bg-teal-50 text-teal-900 dark:border-teal-700 dark:bg-teal-900/40 dark:text-teal-100",
  property: "border-amber-300 bg-amber-50 text-amber-900 dark:border-amber-700 dark:bg-amber-900/40 dark:text-amber-100",
  fdo: "border-brand-200 bg-panel text-ink",
  referenced: "border-dashed border-muted/50 bg-soft text-muted",
  values: "border-teal-300 bg-teal-50 text-teal-900 dark:border-teal-700 dark:bg-teal-900/40 dark:text-teal-100",
  partial:
    "border-dashed border-amber-400 bg-amber-50 text-amber-900 dark:border-amber-600 dark:bg-amber-900/40 dark:text-amber-100",
};

type Data = {
  label: string;
  kind: string;
  size: number;
  direction: Direction;
  clickable: boolean;
  rows?: VizRow[];
  width: number;
};

function VizNodeView({ data }: NodeProps<Node<Data>>) {
  const horizontal = data.direction === "LR";
  if (data.rows) {
    return (
      <div
        className={clsx(
          "rounded-lg border px-2.5 py-1.5 text-xs shadow-sm",
          data.clickable ? "cursor-pointer" : "cursor-grab",
          COLORS[data.kind] ?? COLORS.fdo,
        )}
        style={{ width: data.width }}
      >
        <Handle type="target" position={horizontal ? Position.Left : Position.Top} className="!size-1 !border-0 !bg-muted" />
        <p className="truncate font-semibold leading-[18px]" title={data.label}>
          {data.label}
        </p>
        {data.rows.length > 0 && (
          <ul className="mt-1">
            {data.rows.map((row, i) => (
              <li key={i} className="flex justify-between gap-2 leading-[18px]" title={row.title ?? row.text}>
                <span className="truncate">{row.text}</span>
                {row.note && <span className="shrink-0 tabular-nums opacity-75">{row.note}</span>}
              </li>
            ))}
          </ul>
        )}
        <Handle type="source" position={horizontal ? Position.Right : Position.Bottom} className="!size-1 !border-0 !bg-muted" />
      </div>
    );
  }
  return (
    <div
      className={clsx(
        "rounded-lg border px-2.5 py-1.5 text-xs font-medium shadow-sm",
        data.clickable ? "cursor-pointer" : "cursor-grab",
        COLORS[data.kind] ?? COLORS.fdo,
      )}
      style={{ maxWidth: NODE_MAX, fontSize: 11 + data.size }}
      title={data.label}
    >
      <Handle type="target" position={horizontal ? Position.Left : Position.Top} className="!size-1 !border-0 !bg-muted" />
      {shorten(data.label, 34)}
      <Handle type="source" position={horizontal ? Position.Right : Position.Bottom} className="!size-1 !border-0 !bg-muted" />
    </div>
  );
}

const nodeTypes = { viz: VizNodeView };

const NODE_MAX = 190;
const NODE_HEIGHT = 36;

const nodeWidth = (label: string, size: number) =>
  Math.min(NODE_MAX, 28 + Math.min(label.length, 34) * (6.4 + size * 0.5));

const BOX_WIDTH = 270;
const CENTER_WIDTH = 330;

/** A box is as high as its lines: border and padding 14px, the title 18px, then 4px and 18px per row. */
const boxHeight = (rows: number) => 32 + (rows > 0 ? 4 + rows * 18 : 0);

function dimensions(node: VizNode, size: number): { width: number; height: number } {
  if (node.rows) {
    return { width: node.kind === "center" ? CENTER_WIDTH : BOX_WIDTH, height: boxHeight(node.rows.length) };
  }
  return { width: nodeWidth(node.label, size), height: NODE_HEIGHT + size * 3 };
}

/**
 * A layered layout: every edge points the same way, edges cross as little as possible and nodes never overlap.
 * Components that are not connected are placed side by side.
 */
export function layout(
  nodes: VizNode[],
  edges: VizEdge[],
  direction: Direction = "TB",
  sizes: Map<string, number> = new Map(),
): Map<string, { x: number; y: number }> {
  const graph = new dagre.graphlib.Graph();
  graph.setGraph({ rankdir: direction, nodesep: 34, ranksep: direction === "TB" ? 70 : 120, marginx: 10, marginy: 10 });
  graph.setDefaultEdgeLabel(() => ({}));
  const widths = new Map<string, number>();
  for (const node of nodes) {
    const { width, height } = dimensions(node, sizes.get(node.id) ?? 0);
    widths.set(node.id, width);
    graph.setNode(node.id, { width, height });
  }
  const known = new Set(nodes.map((n) => n.id));
  const seen = new Set<string>();
  for (const edge of edges) {
    const key = `${edge.source}>${edge.target}`;
    if (!known.has(edge.source) || !known.has(edge.target) || edge.source === edge.target || seen.has(key)) continue;
    seen.add(key);
    graph.setEdge(edge.source, edge.target);
  }
  dagre.layout(graph);
  const positions = new Map<string, { x: number; y: number }>();
  for (const node of nodes) {
    const placed = graph.node(node.id);
    // dagre places the center of a node, React Flow its top left corner
    positions.set(node.id, {
      x: (placed?.x ?? 0) - (widths.get(node.id) ?? 0) / 2,
      y: (placed?.y ?? 0) - (placed?.height ?? NODE_HEIGHT) / 2,
    });
  }
  return positions;
}

function Flow({
  nodes,
  edges,
  direction,
  onSelect,
}: {
  nodes: VizNode[];
  edges: VizEdge[];
  direction: Direction;
  onSelect?: (id: string) => void;
}) {
  const { theme } = useTheme();
  const { initialNodes, flowEdges } = useMemo(() => {
    const max = Math.max(1, ...nodes.map((n) => n.weight ?? 0));
    const sizes = new Map(nodes.map((n) => [n.id, n.weight ? Math.round((n.weight / max) * 3) : 0]));
    const positions = layout(nodes, edges, direction, sizes);
    const initialNodes: Node<Data>[] = nodes.map((node) => ({
      id: node.id,
      type: "viz",
      position: positions.get(node.id) ?? { x: 0, y: 0 },
      data: {
        label: node.label,
        kind: node.kind,
        size: sizes.get(node.id) ?? 0,
        direction,
        clickable: onSelect !== undefined && node.kind !== "center",
        rows: node.rows,
        width: dimensions(node, sizes.get(node.id) ?? 0).width,
      },
    }));
    const known = new Set(nodes.map((n) => n.id));
    const flowEdges: Edge[] = edges
      .filter((e) => known.has(e.source) && known.has(e.target))
      .map((e, i) => ({
        id: `${e.source}>${e.target}>${i}`,
        source: e.source,
        target: e.target,
        type: "smoothstep",
        label: e.label ? shorten(e.label.replace(/^.*[:#/]/, ""), 24) : undefined,
        markerEnd: { type: MarkerType.ArrowClosed, width: 14, height: 14, color: "#94a3b8" },
        style: { stroke: "#94a3b8", strokeDasharray: e.dashed ? "5 4" : undefined },
        labelStyle: { fontSize: 10, fill: "var(--color-muted)" },
        labelBgStyle: { fill: "var(--color-surface)" },
      }));
    return { initialNodes, flowEdges };
    // the click handler only matters for how nodes look, not for where they are
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [nodes, edges, direction]);
  const [flowNodes, , onNodesChange] = useNodesState(initialNodes);

  return (
    <ReactFlow
      nodes={flowNodes}
      edges={flowEdges}
      nodeTypes={nodeTypes}
      onNodesChange={onNodesChange}
      colorMode={theme}
      fitView
      fitViewOptions={{ padding: 0.2 }}
      minZoom={0.1}
      nodesConnectable={false}
      nodesDraggable
      onNodeClick={onSelect ? (_, node) => onSelect(node.id) : undefined}
      proOptions={{ hideAttribution: true }}
      aria-label="Graph"
    >
      <Background gap={20} color="var(--color-line)" />
      <Controls showInteractive={false} />
    </ReactFlow>
  );
}

export function GraphView({
  nodes,
  edges,
  onSelect,
  height = 460,
  initialDirection = "TB",
}: {
  nodes: VizNode[];
  edges: VizEdge[];
  onSelect?: (id: string) => void;
  height?: number;
  /** Wide nodes read better one below the other, i.e., left to right. */
  initialDirection?: Direction;
}) {
  const [direction, setDirection] = useState<Direction>(initialDirection);
  const [round, setRound] = useState(0);
  // a new key starts the view afresh, which also undoes what was dragged around
  const key = `${direction}|${round}|${nodes.map((n) => n.id).join(",")}|${edges.length}`;

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted">
        <span>Drag nodes to move them{onSelect ? ", click one to open it" : ""}.</span>
        <div className="flex items-center gap-2">
          <div role="radiogroup" aria-label="Direction" className="flex rounded-lg border border-line bg-panel p-0.5">
            {(
              [
                ["TB", "Top down", ArrowDown],
                ["LR", "Left to right", ArrowRight],
              ] as const
            ).map(([id, name, Icon]) => (
              <button
                key={id}
                type="button"
                role="radio"
                aria-checked={direction === id}
                title={name}
                onClick={() => setDirection(id)}
                className={clsx(
                  "flex items-center gap-1 rounded-md px-2 py-1 font-medium",
                  direction === id ? "bg-ink text-surface" : "hover:text-ink",
                )}
              >
                <Icon className="size-3.5" aria-hidden />
                {name}
              </button>
            ))}
          </div>
          <button type="button" className="btn-ghost px-2.5 py-1.5 text-xs" onClick={() => setRound((r) => r + 1)}>
            <Shuffle className="size-3.5" aria-hidden /> Re-arrange
          </button>
        </div>
      </div>
      <div className="card overflow-hidden" style={{ height }}>
        <Flow key={key} nodes={nodes} edges={edges} direction={direction} onSelect={onSelect} />
      </div>
    </div>
  );
}
