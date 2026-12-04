"use client";

import { useQuery } from "@tanstack/react-query";
import { GitCompareArrows } from "lucide-react";
import Link from "next/link";
import { useMemo } from "react";
import { api } from "@/lib/api";
import { MAX_COMPARE } from "@/lib/compare";
import { useWording } from "@/lib/expertise";
import { parseFilters, serializeFilters } from "@/lib/filters";
import { formatCount } from "@/lib/format";
import { intParam, link, useUrlState } from "@/lib/useUrlState";
import { FacetPanel } from "./FacetPanel";
import { FdoResults, type Selection } from "./FdoResults";
import { FilterBuilder } from "./FilterBuilder";
import { Callout, CopyButton, Empty, ErrorBox, PageHeader, Pager, Spinner } from "./ui";
import { ViewSwitch, useView } from "./ViewSwitch";

const PAGE = 24;

export function FinderPage() {
  const url = useUrlState();
  const wording = useWording();
  const filters = useMemo(() => parseFilters(url.get("f")), [url.params]);
  const search = url.get("s").trim();
  const skip = intParam(url.get("skip"), 0);
  const [view, setView] = useView();
  const active = filters.length > 0 || search !== "";

  const count = useQuery({
    queryKey: ["count", filters, search],
    queryFn: ({ signal }) => api.countFdos(filters, search, signal),
    retry: false,
  });
  const page = useQuery({
    queryKey: ["filter", filters, search, skip],
    queryFn: ({ signal }) => api.filterFdos(filters, search, skip, PAGE, signal),
    retry: false,
    placeholderData: (previous) => previous,
  });

  const columns = [...new Set(filters.map((f) => f.infoType).filter((t): t is string => t !== null))];

  // the picks are in the URL and stay when paging or narrowing the search, so FDOs of different pages can be compared
  const picked = useMemo(() => url.getAll("pick").slice(0, MAX_COMPARE), [url.params]);
  const setPicked = (next: string[]) => url.update({ pick: next });
  const selection: Selection = {
    selected: new Set(picked),
    toggle: (pid) => setPicked(picked.includes(pid) ? picked.filter((p) => p !== pid) : [...picked, pid]),
    full: picked.length >= MAX_COMPARE,
  };

  return (
    <>
      <PageHeader
        title="Find FDOs"
        lead={wording({
          standard: "Combine conditions on info types and values. FDOs must satisfy all of them.",
          guided:
            "Say what the FDOs should have, for example a license or a resource type. Pick from what actually exists in the graph, so you never end up with an empty result by a typo.",
        })}
      />
      <div className="space-y-6">
        <FilterBuilder
          filters={filters}
          search={search}
          onChange={(next) => url.update({ f: serializeFilters(next), skip: null })}
          onSearch={(next) => url.update({ s: next, skip: null })}
        />

        <div className={active ? "grid items-start gap-6 lg:grid-cols-[17rem_minmax(0,1fr)]" : ""}>
        {active && (
          <div className="lg:sticky lg:top-4 lg:max-h-[calc(100vh-2rem)] lg:overflow-y-auto">
            <FacetPanel
              filters={filters}
              search={search}
              onChange={(next) => url.update({ f: serializeFilters(next), skip: null })}
            />
          </div>
        )}
        <section aria-live="polite" className="min-w-0 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <p className="text-sm">
              {count.data ? (
                <>
                  <strong className="text-lg tabular-nums">{formatCount(count.data.count, count.data.exact)}</strong>{" "}
                  <span className="text-muted">
                    {count.data.count === 1 && count.data.exact ? "FDO" : "FDOs"}
                    {!active ? " in total" : " match"}
                  </span>
                </>
              ) : count.isPending ? (
                <Spinner label="Counting" />
              ) : null}
            </p>
            <div className="flex items-center gap-2">
              {active && (
                <CopyButton text={() => window.location.href} label="Copy a link to this search">
                  Copy link
                </CopyButton>
              )}
              <ViewSwitch view={view} onChange={setView} />
            </div>
          </div>

          {count.data && !count.data.exact && (
            <Callout tone="amber">
              {search
                ? `The search looks at the ${count.data.count.toLocaleString("en")} best matches only. Be more specific, or add a condition.`
                : `More than ${count.data.count.toLocaleString("en")} FDOs match. Add a condition to narrow it down.`}
            </Callout>
          )}
          {page.error && <ErrorBox error={page.error} retry={() => void page.refetch()} />}
          {page.data && page.data.length === 0 && (
            <Empty title="No FDO satisfies all conditions">
              {search
                ? "Try other words, allow typos with ~ after a word, or remove a condition."
                : "Remove a condition, or use “contains” instead of picking one exact value."}
            </Empty>
          )}
          {page.data && page.data.length > 0 && (
            <>
              <FdoResults
                pids={page.data}
                view={view}
                columns={columns}
                summarizeLinks
                selection={view === "cards" || view === "table" ? selection : undefined}
              />
              <Pager
                skip={skip}
                limit={PAGE}
                shown={page.data.length}
                total={count.data?.count}
                exact={count.data?.exact}
                onChange={(next) => url.update({ skip: next ? String(next) : null })}
              />
            </>
          )}
        </section>
        </div>
      </div>
      {picked.length > 0 && (
        <div
          role="region"
          aria-label="Selected FDOs"
          className="card sticky bottom-4 z-20 mt-6 flex flex-wrap items-center justify-between gap-3 border-brand-200 px-4 py-3 shadow-lg"
        >
          <p className="text-sm">
            <strong className="tabular-nums">{picked.length}</strong> of {MAX_COMPARE} FDOs selected
            {picked.length < 2 && <span className="text-muted"> · pick at least two to compare</span>}
          </p>
          <div className="flex items-center gap-2">
            <button type="button" className="btn-ghost" onClick={() => setPicked([])}>
              Clear
            </button>
            {picked.length >= 2 ? (
              <Link href={link.compare(picked)} className="btn-primary">
                <GitCompareArrows className="size-4" aria-hidden /> Compare
              </Link>
            ) : (
              <span className="btn-primary pointer-events-none opacity-50" aria-disabled>
                <GitCompareArrows className="size-4" aria-hidden /> Compare
              </span>
            )}
          </div>
        </div>
      )}
    </>
  );
}
