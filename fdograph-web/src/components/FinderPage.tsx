"use client";

import { useQuery } from "@tanstack/react-query";
import { Heart } from "lucide-react";
import Link from "next/link";
import { useMemo, useState } from "react";
import { api } from "@/lib/api";
import { useWording } from "@/lib/expertise";
import { useFavorites } from "@/lib/favorites";
import { MAX_FAVORITES } from "@/lib/favoritesStore";
import { parseFilters, serializeFilters } from "@/lib/filters";
import { formatCount } from "@/lib/format";
import { intParam, useUrlState } from "@/lib/useUrlState";
import { FacetPanel } from "./FacetPanel";
import { FdoResults } from "./FdoResults";
import { FilterBuilder } from "./FilterBuilder";
import { Callout, CopyButton, Empty, ErrorBox, PageHeader, Pager, Spinner } from "./ui";
import { ViewSwitch, useView } from "./ViewSwitch";

const PAGE = 24;
const CHUNK = 1000;

/** Adds the FDOs of a search to the favorites, up to what still fits; it tells how it went. */
function FavoriteAll({
  filters,
  search,
  total,
  exact,
}: {
  filters: Parameters<typeof api.filterFdos>[0];
  search: string;
  total: number;
  exact: boolean;
}) {
  const favorites = useFavorites();
  const [state, setState] = useState<"idle" | "confirm" | "working">("idle");
  const [message, setMessage] = useState<string | null>(null);
  const room = Math.max(0, MAX_FAVORITES - favorites.pids.length);
  const wanted = Math.min(total, room);

  const run = async () => {
    setState("working");
    setMessage(null);
    try {
      const found: string[] = [];
      while (found.length < wanted) {
        const chunk = await api.filterFdos(filters, search, found.length, Math.min(CHUNK, wanted - found.length));
        found.push(...chunk);
        if (chunk.length === 0) break;
      }
      const result = favorites.add(found);
      const parts = [`${result.added.toLocaleString("en")} added`];
      if (result.already > 0) parts.push(`${result.already.toLocaleString("en")} were favorites already`);
      // the two cases that keep a favorite out are told apart: a search that only yields a few, and a full list
      if (found.length < wanted) parts.push("the search returned no more to add");
      if (result.rejected > 0) parts.push("the list is full, so the rest did not fit");
      setMessage(parts.join("; ") + ".");
    } catch (error) {
      setMessage(`Could not add them: ${error instanceof Error ? error.message : "unknown error"}`);
    } finally {
      setState("idle");
    }
  };

  const countText = `${total.toLocaleString("en")}${exact ? "" : "+"}`;
  return (
    <div className="flex flex-wrap items-center gap-2">
      {state === "confirm" ? (
        <>
          <span className="text-sm">
            Add {room >= total ? `all ${countText}` : `the first ${room.toLocaleString("en")} of ${countText}`} to the favorites?
          </span>
          <button type="button" className="btn-primary" onClick={() => void run()}>
            Add
          </button>
          <button type="button" className="btn-ghost" onClick={() => setState("idle")}>
            Cancel
          </button>
        </>
      ) : (
        <button
          type="button"
          className="btn-ghost"
          disabled={state === "working" || total === 0 || room === 0}
          onClick={() => setState("confirm")}
          title={room === 0 ? "The favorites are full" : "Add every FDO that matches this search"}
        >
          <Heart className="size-4 text-rose-500" aria-hidden />
          {state === "working" ? "Adding…" : `Favorite all ${countText}`}
        </button>
      )}
      {message && (
        <span role="status" className="text-sm text-muted">
          {message}{" "}
          <Link href="/favorites" className="text-brand-600 hover:underline">
            Open favorites
          </Link>
        </span>
      )}
    </div>
  );
}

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
              {active && count.data && count.data.count > 0 && (
                  <FavoriteAll filters={filters} search={search} total={count.data.count} exact={count.data.exact} />
              )}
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
    </>
  );
}
