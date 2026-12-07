"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo } from "react";
import { api } from "@/lib/api";
import { useExpertise } from "@/lib/expertise";
import { useUrlState, link } from "@/lib/useUrlState";
import { FavoriteButton } from "./FavoriteButton";
import { FdoResults, ValueText, typeLabel } from "./FdoResults";
import { GraphViewLoader, type VizEdge, type VizNode } from "./GraphViewLoader";
import { CopyButton, Empty, ErrorBox, ExportCsv, Mono, PageHeader, Skeleton } from "./ui";
import { ViewSwitch, useView } from "./ViewSwitch";
import type { FdoSummary } from "@/lib/schemas";

function Attributes({ fdo }: { fdo: FdoSummary }) {
  const { level } = useExpertise();
  const groups = useMemo(() => {
    const map = new Map<string, FdoSummary["attributes"]>();
    for (const a of fdo.attributes) map.set(a.infoType, [...(map.get(a.infoType) ?? []), a]);
    return [...map.values()];
  }, [fdo]);
  return (
    <div className="space-y-2">
      <div className="flex justify-end">
        <ExportCsv
          filename={`fdo-${fdo.pid.replace(/[^\w.-]+/g, "_")}`}
          header={["Info type", "Info type name", "Value", "Value name"]}
          rows={() => fdo.attributes.map((a) => [a.infoType, a.infoTypeName, a.value, a.valueName])}
        />
      </div>
      <div className="card divide-y divide-line">
      {groups.map((group) => {
        const first = group[0]!;
        return (
          <div key={first.infoType} className="grid gap-1 px-4 py-3 text-sm sm:grid-cols-[14rem_1fr] sm:gap-4">
            <div>
              <Link href={link.infoType(first.infoType)} className="font-medium hover:text-brand-600">
                {typeLabel(first)}
              </Link>
              {(level === "expert" || first.infoTypeName === null) && <div><Mono>{first.infoType}</Mono></div>}
            </div>
            <ul className="space-y-1">
              {group.map((a) => (
                <li key={a.value} className="break-words">
                  <ValueText attribute={a} />
                  {level === "expert" && a.valueName && <Mono className="ml-2">{a.value}</Mono>}
                </li>
              ))}
            </ul>
          </div>
        );
      })}
      </div>
    </div>
  );
}

function Around({ fdo, referrers }: { fdo: FdoSummary; referrers: string[] }) {
  const router = useRouter();
  const { data } = useQuery({
    queryKey: ["summaries", referrers.join("\n")],
    queryFn: ({ signal }) => api.summaries(referrers, signal),
    enabled: referrers.length > 0,
  });
  const { nodes, edges } = useMemo(() => {
    const nodes = new Map<string, VizNode>([[fdo.pid, { id: fdo.pid, label: fdo.title, kind: "center" }]]);
    const edges: VizEdge[] = [];
    for (const a of fdo.attributes) {
      if (!a.fdo) continue;
      nodes.set(a.value, { id: a.value, label: a.valueName ?? a.value, kind: "fdo" });
      edges.push({ source: fdo.pid, target: a.value, label: typeLabel(a) });
    }
    for (const other of data ?? []) {
      nodes.set(other.pid, { id: other.pid, label: other.title, kind: "fdo" });
      for (const a of other.attributes) {
        if (a.fdo && a.value === fdo.pid) edges.push({ source: other.pid, target: fdo.pid, label: typeLabel(a) });
      }
    }
    return { nodes: [...nodes.values()], edges };
  }, [fdo, data]);
  if (edges.length === 0) {
    return <Empty title="Not linked to other FDOs">This FDO neither references nor is referenced by another one.</Empty>;
  }
  return <GraphViewLoader nodes={nodes} edges={edges} height={380} onSelect={(pid) => router.push(link.fdo(pid))} />;
}

export function FdoDetailPage() {
  const url = useUrlState();
  const pid = url.get("pid");
  const [view, setView] = useView(["table", "graph", "raw"]);
  const detail = useQuery({
    queryKey: ["summaries", pid],
    queryFn: ({ signal }) => api.summaries([pid], signal),
    enabled: pid !== "",
  });
  const referrers = useQuery({
    queryKey: ["backlinks", pid],
    queryFn: ({ signal }) => api.backlinks(pid, undefined, 0, 25, signal),
    enabled: pid !== "",
  });

  if (!pid) return <Empty title="No FDO chosen">Open an FDO from a search result.</Empty>;
  if (detail.error) return <ErrorBox error={detail.error} retry={() => void detail.refetch()} />;
  if (detail.isPending) return <Skeleton className="h-64" />;
  const fdo = detail.data[0];
  if (!fdo) return <Empty title="The graph does not know this FDO">{pid}</Empty>;

  return (
    <>
      <Link href="/fdos" className="mb-4 inline-flex items-center gap-1 text-sm text-muted hover:text-ink">
        <ArrowLeft className="size-4" aria-hidden /> Find FDOs
      </Link>
      <PageHeader
        title={fdo.title}
        lead={
          <span className="inline-flex items-center gap-2">
            <Mono>{fdo.pid}</Mono>
            <CopyButton text={fdo.pid} label="Copy PID" className="rounded p-1 hover:bg-soft" />
          </span>
        }
        actions={
          <div className="flex items-center gap-2">
            <FavoriteButton pid={fdo.pid} title={fdo.title} withText />
            <ViewSwitch view={view} onChange={setView} allowed={["table", "graph", "raw"]} />
          </div>
        }
      />
      <div className="space-y-6">
        {view === "table" && <Attributes fdo={fdo} />}
        {view === "graph" && <Around fdo={fdo} referrers={referrers.data ?? []} />}
        {view === "raw" && <FdoResults pids={[fdo.pid]} view="raw" />}

        {(referrers.data?.length ?? 0) > 0 && view !== "graph" && (
          <section>
            <h2 className="mb-3 font-semibold">Referenced by</h2>
            <FdoResults pids={referrers.data ?? []} view="table" />
          </section>
        )}
      </div>
    </>
  );
}
