"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useMemo } from "react";
import { api } from "@/lib/api";
import { MAX_COMPARE, compare, comparisonGraph } from "@/lib/compare";
import { plural } from "@/lib/format";
import { link, useUrlState } from "@/lib/useUrlState";
import { GraphView } from "./GraphView";
import { Callout, Empty, ErrorBox, Mono, PageHeader, Skeleton } from "./ui";

/** Sets the attributes of the FDOs picked in the finder side by side as a graph. The FDOs are in the URL. */
export function ComparePage() {
  const url = useUrlState();
  const pids = useMemo(() => [...new Set(url.getAll("pid"))].slice(0, MAX_COMPARE), [url.params]);
  const { data, error, isPending, refetch } = useQuery({
    queryKey: ["summaries", pids.join("\n")],
    queryFn: ({ signal }) => api.summaries(pids, signal),
    enabled: pids.length >= 2,
  });
  const graph = useMemo(() => (data ? comparisonGraph(compare(data), data.length) : undefined), [data]);

  return (
    <>
      <PageHeader
        title="Compare FDOs"
        lead="What the FDOs have in common sits in the center. Where an info type has different values, they are listed in a node of its own, with the number of FDOs that have each. Info types that only some FDOs have hang off the center with a dashed line and tell which FDOs have them."
        actions={
          <Link
            href={`/fdos?${pids.map((p) => `pick=${encodeURIComponent(p)}`).join("&")}`}
            className="btn-ghost"
            onClick={(e) => {
              // coming from the finder, going back restores its filters
              if (document.referrer.startsWith(window.location.origin) && window.history.length > 1) {
                e.preventDefault();
                window.history.back();
              }
            }}
          >
            <ArrowLeft className="size-4" aria-hidden /> Back to Find FDOs
          </Link>
        }
      />
      {pids.length < 2 ? (
        <Empty title="Pick at least two FDOs">
          Select FDOs with the checkboxes under <Link href="/fdos" className="text-brand-600 hover:underline">Find FDOs</Link>,
          then choose Compare.
        </Empty>
      ) : error ? (
        <ErrorBox error={error} retry={() => void refetch()} />
      ) : isPending || !data || !graph ? (
        <Skeleton className="h-[480px]" />
      ) : (
        <div className="space-y-4">
          {data.length < pids.length && (
            <Callout tone="amber">
              {pids.length - data.length} of the {pids.length} FDOs could not be found and are left out.
            </Callout>
          )}
          <ol className="card divide-y divide-line text-sm" aria-label="The compared FDOs">
            {data.map((fdo, i) => (
              <li key={fdo.pid} className="flex items-baseline gap-3 px-4 py-2">
                <span className="w-7 shrink-0 font-semibold tabular-nums text-brand-600">#{i + 1}</span>
                <Link href={link.fdo(fdo.pid)} className="min-w-0 flex-1 truncate font-medium hover:text-brand-600" title={fdo.title}>
                  {fdo.title}
                </Link>
                <Mono className="hidden shrink-0 sm:block">{fdo.pid}</Mono>
                <span className="shrink-0 text-xs text-muted">
                  {fdo.attributes.length} {plural(fdo.attributes.length, "attribute")}
                </span>
              </li>
            ))}
          </ol>
          <GraphView nodes={graph.nodes} edges={graph.edges} height={760} initialDirection="LR" />
        </div>
      )}
    </>
  );
}
