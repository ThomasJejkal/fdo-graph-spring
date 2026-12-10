"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useMemo } from "react";
import { api } from "@/lib/api";
import { MAX_COMPARE, compare, comparisonGraph, sharedByType } from "@/lib/compare";
import { plural } from "@/lib/format";
import { link, useUrlState } from "@/lib/useUrlState";
import { ValueText } from "./FdoResults";
import { GraphViewLoader } from "./GraphViewLoader";
import { Callout, Empty, ErrorBox, Mono, PageHeader, Skeleton } from "./ui";

/** What all compared FDOs have in common, one info type per row with its values rendered as on the details page. */
function SharedRows({ shared }: { shared: ReturnType<typeof compare>["shared"] }) {
  const rows = sharedByType(shared);
  return (
    <section aria-labelledby="shared-title" className="space-y-2">
      <h2 id="shared-title" className="font-semibold">
        Shared by all FDOs <span className="font-normal text-muted">({rows.length} info {plural(rows.length, "type")})</span>
      </h2>
      {rows.length === 0 ? (
        <Callout>No attribute has the same value in all of them.</Callout>
      ) : (
        <div className="card overflow-hidden">
          {rows.map((row, i) => (
            <div
              key={row.infoType}
              className={`grid gap-1 px-4 py-2.5 text-sm sm:grid-cols-[14rem_1fr] sm:gap-4 ${i % 2 === 1 ? "bg-soft" : ""}`}
            >
              <Link href={link.infoType(row.infoType)} className="font-medium hover:text-brand-600">
                {row.name}
              </Link>
              <ul className="min-w-0 space-y-1">
                {row.attributes.map((a) => (
                  <li key={a.value} className="break-words">
                    <ValueText attribute={a} />
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}

/** Sets the attributes of the FDOs chosen from the favorites side by side. The FDOs are in the URL. */
export function ComparePage() {
  const url = useUrlState();
  const pids = useMemo(() => [...new Set(url.getAll("pid"))].slice(0, MAX_COMPARE), [url.params]);
  const { data, error, isPending, refetch } = useQuery({
    queryKey: ["summaries", pids.join("\n")],
    queryFn: ({ signal }) => api.summaries(pids, signal),
    enabled: pids.length >= 2,
  });
  const comparison = useMemo(() => (data ? compare(data) : undefined), [data]);
  const graph = useMemo(() => (data && comparison ? comparisonGraph(comparison, data.length) : undefined), [data, comparison]);

  return (
    <>
      <PageHeader
        title="Compare FDOs"
        lead="What all FDOs have in common is listed first, one info type per row. Below, the graph shows where they differ:
        an info type with different values has a node of its own, with the number of FDOs that have each.
        Info types that only some FDOs have hang off the center with a dashed line and tell which FDOs have them."
        actions={
          <Link
            href="/favorites"
            className="btn-ghost"
          >
            <ArrowLeft className="size-4" aria-hidden /> Back to favorites
          </Link>
        }
      />
      {pids.length < 2 ? (
        <Empty title="Pick at least two FDOs">
          Select two or more under{" "}
          <Link href="/favorites" className="text-brand-600 hover:underline">
            Favorites
          </Link>
          , then choose Compare.
        </Empty>
      ) : error ? (
        <ErrorBox error={error} retry={() => void refetch()} />
      ) : isPending || !data || !graph || !comparison ? (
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
          <SharedRows shared={comparison.shared} />
          <h2 className="font-semibold">Differences</h2>
          <GraphViewLoader nodes={graph.nodes} edges={graph.edges} height={760} initialDirection="LR" />
        </div>
      )}
    </>
  );
}
