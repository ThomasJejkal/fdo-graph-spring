"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowRight, Calendar, ExternalLink, Scale, User } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo, type CSSProperties } from "react";
import clsx from "clsx";
import { api } from "@/lib/api";
import { cardFacts, hueOf, kindLabel } from "@/lib/card";
import { type ViewMode } from "@/lib/expertise";
import { isUrl, label, orcidShort, plural, shorten } from "@/lib/format";
import type { FdoAttribute, FdoSummary } from "@/lib/schemas";
import { link } from "@/lib/useUrlState";
import { GraphView, type VizEdge, type VizNode } from "./GraphView";
import { Badge, Empty, ErrorBox, ExportCsv, Mono, Skeleton } from "./ui";

/** Shows a value as what it is: a link to an FDO, a person, an external URL, or text. */
export function ValueText({ attribute }: { attribute: FdoAttribute }) {
  const text = attribute.valueName ?? attribute.value;
  if (attribute.fdo) {
    return (
      <Link href={link.fdo(attribute.value)} className="text-brand-600 hover:underline">
        {shorten(text, 70)}
      </Link>
    );
  }
  if (/^https?:\/\/(orcid|ror)\.org\//.test(attribute.value)) {
    return (
      <Link href={link.entity(attribute.value)} className="text-brand-600 hover:underline">
        {attribute.valueName ?? orcidShort(attribute.value)}
      </Link>
    );
  }
  if (isUrl(attribute.value)) {
    return (
      <a
        href={attribute.value}
        target="_blank"
        rel="noreferrer noopener"
        className="inline-flex items-center gap-1 text-brand-600 hover:underline"
      >
        {shorten(text, 60)}
        <ExternalLink className="size-3 shrink-0" aria-hidden />
      </a>
    );
  }
  return <span>{shorten(text, 120)}</span>;
}

export const typeLabel = (a: { infoType: string; infoTypeName: string | null }) => label(a.infoTypeName, a.infoType);

function Cards({ fdos }: { fdos: FdoSummary[] }) {
  return (
    <ul className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
      {fdos.map((fdo) => {
        const facts = cardFacts(fdo);
        const kind = facts.kind ? kindLabel(facts.kind) : undefined;
        const style = facts.kind ? ({ "--hue": hueOf(facts.kind) } as CSSProperties) : undefined;
        return (
          <li key={fdo.pid} className={clsx("card flex flex-col gap-3 p-4", style && "type-stripe")} style={style}>
            <div className="min-w-0 space-y-1">
              {kind && (
                <span className="type-badge" title={facts.kind}>
                  {shorten(kind, 40)}
                </span>
              )}
              <Link href={link.fdo(fdo.pid)} className="line-clamp-2 block font-medium hover:text-brand-600" title={fdo.title}>
                {fdo.title}
              </Link>
              <Mono className="line-clamp-1 block">{fdo.pid}</Mono>
            </div>
            <dl className="space-y-1 text-sm">
              {facts.contact && (
                <div className="flex items-center gap-2" title={facts.contact}>
                  <dt className="sr-only">Contact</dt>
                  <User className="size-3.5 shrink-0 text-muted" aria-hidden />
                  <dd className="truncate">{shorten(facts.contact, 60)}</dd>
                </div>
              )}
              {facts.license && (
                <div className="flex items-center gap-2" title={facts.license}>
                  <dt className="sr-only">License</dt>
                  <Scale className="size-3.5 shrink-0 text-muted" aria-hidden />
                  <dd className="truncate">{shorten(facts.license, 40)}</dd>
                </div>
              )}
              {facts.date && (
                <div className="flex items-center gap-2">
                  <dt className="sr-only">Date</dt>
                  <Calendar className="size-3.5 shrink-0 text-muted" aria-hidden />
                  <dd>{facts.date}</dd>
                </div>
              )}
            </dl>
            <div className="mt-auto flex items-center justify-between gap-2 pt-1 text-xs text-muted">
              <span>
                {facts.attributes} {plural(facts.attributes, "attribute")}
              </span>
              <Link href={link.fdo(fdo.pid)} className="inline-flex items-center gap-1 font-medium text-brand-600 hover:underline">
                Details <ArrowRight className="size-3.5" aria-hidden />
              </Link>
            </div>
          </li>
        );
      })}
    </ul>
  );
}
function Table({ fdos, columns }: { fdos: FdoSummary[]; columns: string[] }) {
  const names = useMemo(() => {
    const map = new Map<string, string>();
    for (const fdo of fdos) for (const a of fdo.attributes) map.set(a.infoType, typeLabel(a));
    return map;
  }, [fdos]);
  const csvHeader = ["Title", "PID", ...columns.map((c) => names.get(c) ?? c)];
  const csvRows = () =>
    fdos.map((fdo) => [
      fdo.title,
      fdo.pid,
      ...columns.map((c) =>
        fdo.attributes
          .filter((a) => a.infoType === c)
          .map((a) => a.valueName ?? a.value)
          .join(" | "),
      ),
    ]);
  return (
    <div className="space-y-2">
      <div className="flex justify-end">
        <ExportCsv filename="fdos" header={csvHeader} rows={csvRows} />
      </div>
      <div className="card overflow-x-auto">
      <table className="w-full text-left text-sm">
        <thead className="border-b border-line bg-soft text-xs uppercase tracking-wide text-muted">
          <tr>
            <th className="px-3 py-2 font-medium">Title</th>
            <th className="px-3 py-2 font-medium">PID</th>
            {columns.map((c) => (
              <th key={c} className="px-3 py-2 font-medium">
                {names.get(c) ?? c}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {fdos.map((fdo) => (
            <tr key={fdo.pid} className="align-top hover:bg-soft">
              <td className="max-w-xs px-3 py-2 font-medium">
                <Link href={link.fdo(fdo.pid)} className="hover:text-brand-600">
                  {fdo.title}
                </Link>
              </td>
              <td className="px-3 py-2">
                <Mono>{fdo.pid}</Mono>
              </td>
              {columns.map((c) => (
                <td key={c} className="max-w-xs px-3 py-2">
                  <div className="flex flex-col gap-0.5">
                    {fdo.attributes
                      .filter((a) => a.infoType === c)
                      .slice(0, 3)
                      .map((a) => (
                        <ValueText key={a.value} attribute={a} />
                      ))}
                  </div>
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
      </div>
    </div>
  );
}

function FdoGraph({ fdos }: { fdos: FdoSummary[] }) {
  const router = useRouter();
  const { nodes, edges } = useMemo(() => {
    const nodes = new Map<string, VizNode>();
    const edges: VizEdge[] = [];
    for (const fdo of fdos) nodes.set(fdo.pid, { id: fdo.pid, label: fdo.title, kind: "fdo" });
    for (const fdo of fdos) {
      for (const a of fdo.attributes) {
        if (!a.fdo) continue;
        if (!nodes.has(a.value)) nodes.set(a.value, { id: a.value, label: a.valueName ?? a.value, kind: "referenced" });
        edges.push({ source: fdo.pid, target: a.value, label: typeLabel(a) });
      }
    }
    return { nodes: [...nodes.values()], edges };
  }, [fdos]);
  if (edges.length === 0) {
    return (
      <Empty title="These FDOs do not reference each other">
        The graph view shows links between FDOs, such as data pointing to its metadata. Try the table or cards.
      </Empty>
    );
  }
  return <GraphView nodes={nodes} edges={edges} onSelect={(pid) => router.push(link.fdo(pid))} />;
}

export function FdoResults({
  pids,
  view,
  columns = [],
}: {
  pids: string[];
  view: ViewMode;
  /** Info types shown as table columns, e.g., the one the user filtered by. */
  columns?: string[];
}) {
  const key = pids.join("\n");
  const { data, error, isPending, refetch } = useQuery({
    queryKey: ["summaries", key],
    queryFn: ({ signal }) => api.summaries(pids, signal),
    enabled: pids.length > 0,
  });

  if (pids.length === 0) return null;
  if (error) return <ErrorBox error={error} retry={() => void refetch()} />;
  if (isPending) {
    return (
      <div className="grid gap-4 md:grid-cols-2" aria-busy>
        {Array.from({ length: Math.min(pids.length, 4) }, (_, i) => (
          <Skeleton key={i} className="h-40" />
        ))}
      </div>
    );
  }
  // the summaries come in the order of the PIDs; keep it
  const fdos = data;
  if (view === "raw") {
    return (
      <pre className="card max-h-[70vh] overflow-auto bg-[#0b1220] p-4 font-mono text-xs leading-relaxed text-slate-100">
        {JSON.stringify(fdos, null, 2)}
      </pre>
    );
  }
  if (view === "graph") return <FdoGraph fdos={fdos} />;
  if (view === "table") return <Table fdos={fdos} columns={columns} />;
  return <Cards fdos={fdos} />;
}

export function KindBadge({ kind }: { kind: string }) {
  return <Badge tone={kind === "property" ? "amber" : "teal"}>{kind === "property" ? "shared term" : "info type"}</Badge>;
}
