"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowLeft, Search } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo, useState } from "react";
import clsx from "clsx";
import { api } from "@/lib/api";
import type { ValueRow } from "@/lib/schemas";
import { useExpertise } from "@/lib/expertise";
import { formatFull, label, percent, shorten } from "@/lib/format";
import { useDebounced } from "@/lib/useDebounced";
import { intParam, link, useUrlState } from "@/lib/useUrlState";
import { FdoResults, KindBadge } from "./FdoResults";
import { GraphViewLoader, type VizEdge, type VizNode } from "./GraphViewLoader";
import { Callout, Empty, ErrorBox, ExportCsv, Mono, PageHeader, Pager, Skeleton } from "./ui";
import { ViewSwitch, useView } from "./ViewSwitch";
import { OrcidIcon } from "@/lib/orcid";

const PAGE = 24;

function Neighborhood({ pid }: { pid: string }) {
  const url = useUrlState();
  const router = useRouter();
  const depth = Math.min(3, Math.max(1, intParam(url.get("depth"), 1, 1)));
  const { data, error, isPending } = useQuery({
    queryKey: ["neighborhood", pid, depth],
    queryFn: ({ signal }) => api.neighborhood(pid, depth, signal),
    placeholderData: (previous) => previous,
  });
  const { nodes, edges } = useMemo(() => {
    if (!data) return { nodes: [] as VizNode[], edges: [] as VizEdge[] };
    return {
      nodes: data.nodes.map((n) => ({
        id: n.id,
        label: n.label,
        kind: n.id === data.center ? "center" : n.kind,
        weight: n.weight,
      })),
      edges: data.edges.map((e) => ({ source: e.source, target: e.target, label: e.predicate })),
    };
  }, [data]);

  if (error) return <ErrorBox error={error} />;
  if (isPending) return <Skeleton className="h-96" />;
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-3 text-sm">
        <div className="flex items-center gap-3 text-xs text-muted">
          <span className="flex items-center gap-1.5">
            <span className="size-2.5 rounded bg-teal-200" /> info type
          </span>
          <span className="flex items-center gap-1.5">
            <span className="size-2.5 rounded bg-amber-200" /> shared term
          </span>
          <span>larger = used by more FDOs</span>
        </div>
        <div role="radiogroup" aria-label="Mappings to follow" className="flex items-center gap-2">
          <span className="text-muted">Follow</span>
          {[1, 2, 3].map((d) => (
            <button
              key={d}
              type="button"
              role="radio"
              aria-checked={depth === d}
              onClick={() => url.update({ depth: d === 1 ? null : String(d) })}
              className={clsx("chip px-2.5", depth === d && "bg-ink text-surface")}
            >
              {d} {d === 1 ? "mapping" : "mappings"}
            </button>
          ))}
        </div>
      </div>
      {data && data.nodes.length <= 1 ? (
        <Empty title="Not mapped to anything yet">
          FDOs using this info type can only be found by this exact type. A mapping to a shared term would make it
          comparable with others.
        </Empty>
      ) : (
        <GraphViewLoader nodes={nodes} edges={edges} onSelect={(id) => router.push(link.infoType(id))} />
      )}
      {data?.truncated && <Callout tone="amber">Showing the nearest {data.nodes.length} info types only.</Callout>}
    </div>
  );
}

function Values({ pid, fdoCount }: { pid: string; fdoCount: number }) {
  const { level } = useExpertise();
  const [text, setText] = useState("");
  const q = useDebounced(text).trim();
  const { data, error, isFetching } = useQuery({
    queryKey: ["values", pid, q],
    queryFn: ({ signal }) => api.values(pid, q, 0, 30, signal),
    placeholderData: (previous) => previous,
  });
  const max = Math.max(1, ...(data ?? []).map((v) => v.occurrences));
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="relative w-full max-w-sm">
        <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400" aria-hidden />
        <input
          className="input pl-9"
          type="search"
          aria-label="Search values"
          placeholder="Search the values"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
      </div>
        <ExportCsv
          filename={`values-${pid.replace(/[^\w.-]+/g, "_")}`}
          title="Download all values of this info type as a CSV file"
          header={["Value", "Name", "FDOs"]}
          rows={async () => {
            const rows: ValueRow[] = [];
            for (let skipped = 0; skipped < 50_000; skipped += 1000) {
              const chunk = await api.values(pid, q, skipped, 1000);
              rows.push(...chunk);
              if (chunk.length < 1000) break;
            }
            return rows.map((v) => [v.value, v.name, v.occurrences]);
          }}
        />
      </div>
      {error && <ErrorBox error={error} />}
      {data && data.length === 0 && !isFetching && <Empty title="No values" />}
      <ul className="card divide-y divide-line" aria-busy={isFetching}>
        {(data ?? []).map((v) => (
          <li key={v.value}>
            <Link
              href={link.find([{ infoType: pid, values: [v.value], exact: true }])}
              className="group grid grid-cols-[1fr_auto] items-center gap-x-4 px-4 py-2.5 text-sm hover:bg-soft"
              title="Show the FDOs with this value"
            >
              <span className="min-w-0">
                <span className="block truncate group-hover:text-brand-600">{shorten(v.name ?? v.value, 90)}</span>
                {v.name && level !== "guided" && <Mono>{shorten(v.value, 90)}</Mono>}
              </span>
              <span className="tabular-nums text-muted">
                {formatFull(v.occurrences)} {fdoCount > 0 && <span className="text-xs">({percent(v.occurrences, fdoCount)}%)</span>}
              </span>
              <span className="col-span-2 mt-1.5 h-1 overflow-hidden rounded-full bg-soft">
                <span className="block h-full rounded-full bg-brand-500/70" style={{ width: `${Math.max(2, percent(v.occurrences, max))}%` }} />
              </span>
            </Link>
          </li>
        ))}
      </ul>
      <p className="text-xs text-muted">Click a value to see its FDOs.</p>
    </div>
  );
}

function Fdos({ pid }: { pid: string }) {
  const url = useUrlState();
  const skip = intParam(url.get("skip"), 0);
  const [view, setView] = useView(["cards", "table", "raw"]);
  const { data, error } = useQuery({
    queryKey: ["by-info-type", pid, skip],
    queryFn: ({ signal }) => api.byInfoType(pid, "", skip, PAGE, signal),
    placeholderData: (previous) => previous,
  });
  const pids = useMemo(() => [...new Set((data?.items ?? []).map((i) => i.pid))], [data]);
  const types = useMemo(() => [...new Set((data?.items ?? []).map((i) => i.infoType))], [data]);
  if (error) return <ErrorBox error={error} />;
  if (!data) return <Skeleton className="h-48" />;
  if (data.items.length === 0) return <Empty title="No FDO has this info type" />;
  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between">
        <p className="text-sm text-muted">
          {data.exact ? formatFull(data.total) : `${formatFull(data.total)}+`} attributes, with the value of each
        </p>
        <div className="flex items-center gap-2">
        <ExportCsv
          filename={`fdos-${pid.replace(/[^\w.-]+/g, "_")}`}
          title="Download this page of FDOs and their values as a CSV file"
          header={["PID", "Info type", "Value", "Value name"]}
          rows={() => data.items.map((i) => [i.pid, i.infoType, i.value, i.valueName])}
        />
        <ViewSwitch view={view} onChange={setView} allowed={["cards", "table", "raw"]} />
        </div>
      </div>
      <FdoResults pids={pids} view={view} columns={types} />
      <Pager
        skip={skip}
        limit={PAGE}
        shown={data.items.length}
        total={data.total}
        exact={data.exact}
        onChange={(next) => url.update({ skip: next ? String(next) : null })}
      />
    </div>
  );
}

function Mappings({ pid }: { pid: string }) {
  const { data, error } = useQuery({ queryKey: ["mappings", pid], queryFn: ({ signal }) => api.mappings(pid, signal) });
  if (error) return <ErrorBox error={error} />;
  if (!data) return <Skeleton className="h-32" />;
  if (data.length === 0) return <Empty title="No mappings" />;
  return (
    <div className="space-y-2">
      <div className="flex justify-end">
        <ExportCsv
          filename={`mappings-${pid.replace(/[^\w.-]+/g, "_")}`}
          header={["Subject", "Subject label", "Predicate", "Object", "Object label", "Justification", "Date", "Author", "Author label"]}
          rows={() =>
            data.map((m) => [m.subjectId, m.subjectLabel, m.predicateId, m.objectId, m.objectLabel, m.mappingJustification, m.mappingDate, m.authorId, m.authorLabel])
          }
        />
      </div>
    <div className="card overflow-x-auto">
      <table className="w-full text-left text-sm">
        <thead className="border-b border-line bg-soft text-xs uppercase tracking-wide text-muted">
          <tr>
            {["Subject", "Predicate", "Object", "Justification", "Author"].map((h) => (
              <th key={h} className="px-3 py-2 font-medium">{h}</th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {data.map((m, i) => (
            <tr key={i}>
              <td className="px-3 py-2">{m.subjectLabel ?? m.subjectId}</td>
              <td className="px-3 py-2 font-mono text-xs">{m.predicateId}</td>
              <td className="px-3 py-2">{m.objectLabel ?? m.objectId}</td>
              <td className="px-3 py-2 text-muted">{m.mappingJustification?.replace(/^.*[:#/]/, "")}</td>
              <td className="px-3 py-2 text-muted">
                <Link href={m.authorId ?? ""} target={"_blank"} className="mb-4 inline-flex items-center gap-1 text-sm text-muted hover:text-ink">
                 {m.authorLabel}  <OrcidIcon className="size-4" aria-hidden />
                </Link>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
    </div>
  );
}

const TABS = [
  { id: "relations", label: "Relations" },
  { id: "values", label: "Values" },
  { id: "fdos", label: "FDOs" },
  { id: "mappings", label: "Mappings" },
] as const;

export function InfoTypeDetailPage() {
  const url = useUrlState();
  const pid = url.get("pid");
  const tab = TABS.find((t) => t.id === url.get("tab"))?.id ?? "relations";
  const { data, error, refetch, isPending } = useQuery({
    queryKey: ["info-type", pid],
    queryFn: ({ signal }) => api.infoType(pid, signal),
    enabled: pid !== "",
  });

  if (!pid) return <Empty title="No info type chosen" />;
  if (error) return <ErrorBox error={error} retry={() => void refetch()} />;
  if (isPending) return <Skeleton className="h-64" />;

  return (
    <>
      <Link href="/info-types" className="mb-4 inline-flex items-center gap-1 text-sm text-muted hover:text-ink">
        <ArrowLeft className="size-4" aria-hidden /> Info types
      </Link>
      <PageHeader
        title={label(data.name, data.pid)}
        lead={
          <span className="flex flex-wrap items-center gap-2">
            <KindBadge kind={data.kind} />
            <Mono>{data.pid}</Mono>
          </span>
        }
      />
      {data.description && <p className="-mt-3 mb-6 max-w-3xl text-sm text-muted">{data.description}</p>}
      <dl className="mb-6 grid grid-cols-2 gap-3 sm:grid-cols-4">
        {[
          ["FDOs", data.fdoCount],
          ["Different values", data.distinctValues],
          ["Mappings", data.mappings],
          ["Subsumes", data.subsumes],
        ].map(([name, value]) => (
          <div key={name} className="card p-3">
            <dt className="label">{name}</dt>
            <dd className="text-xl font-semibold tabular-nums">{formatFull(value as number)}</dd>
          </div>
        ))}
      </dl>

      <div role="tablist" className="mb-5 flex gap-1 border-b border-line">
        {TABS.map((t) => (
          <button
            key={t.id}
            role="tab"
            type="button"
            aria-selected={tab === t.id}
            onClick={() => url.update({ tab: t.id === "relations" ? null : t.id, skip: null })}
            className={clsx(
              "-mb-px border-b-2 px-4 py-2 text-sm font-medium",
              tab === t.id ? "border-brand-600 text-brand-700" : "border-transparent text-muted hover:text-ink",
            )}
          >
            {t.label}
          </button>
        ))}
      </div>
      <div role="tabpanel">
        {tab === "relations" && <Neighborhood pid={pid} />}
        {tab === "values" && <Values pid={pid} fdoCount={data.fdoCount} />}
        {tab === "fdos" && <Fdos pid={pid} />}
        {tab === "mappings" && <Mappings pid={pid} />}
      </div>
    </>
  );
}
