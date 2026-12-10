"use client";

import dynamic from "next/dynamic";
import { Skeleton } from "./ui";
import type { VizEdge, VizNode } from "./GraphView";

/** GraphView pulls in @xyflow/react and dagre, so it is loaded lazily, only once a graph actually renders. */
const GraphView = dynamic(
  () => import("./GraphView").then((m) => m.GraphView),
  {
    ssr: false,
    loading: () => <Skeleton className="h-64 w-full" />,
  },
);

export type { VizEdge, VizNode };

export function GraphViewLoader({
  nodes,
  edges,
  onSelect,
  height,
  initialDirection,
}: {
  nodes: VizNode[];
  edges: VizEdge[];
  onSelect?: (id: string) => void;
  height?: number;
  initialDirection?: "TB" | "LR";
}) {
  return <GraphView nodes={nodes} edges={edges} onSelect={onSelect} height={height} initialDirection={initialDirection} />;
}
