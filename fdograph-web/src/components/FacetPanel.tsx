"use client";

import { useQuery } from "@tanstack/react-query";
import { Check } from "lucide-react";
import clsx from "clsx";
import { useState } from "react";
import { api, type FilterSpec } from "@/lib/api";
import { dropExactValue, hasExactValue, addValue } from "@/lib/filters";
import { formatFull, label, shorten } from "@/lib/format";
import { licenseName } from "@/lib/card";
import type { Facet } from "@/lib/schemas";
import { Skeleton } from "./ui";

const SHOWN = 5;

/** A license URL reads better as its short name; any other value is shown as it is. */
const valueText = (infoType: string, name: string | null, value: string) =>
  name ?? (/licen[cs]e|rights/i.test(infoType) ? licenseName(value) : value);

function FacetBox({
  facet,
  filters,
  onChange,
}: {
  facet: Facet;
  filters: FilterSpec[];
  onChange: (filters: FilterSpec[]) => void;
}) {
  const [all, setAll] = useState(false);
  const values = all ? facet.values : facet.values.slice(0, SHOWN);
  const hidden = facet.values.length - values.length;
  return (
    <section className="space-y-1.5">
      <h3 className="flex items-baseline justify-between gap-2 text-sm font-medium">
        <span className="truncate" title={facet.infoType}>
          {label(facet.infoTypeName, facet.infoType)}
        </span>
        <span className="shrink-0 text-xs font-normal tabular-nums text-muted">{formatFull(facet.fdoCount)}</span>
      </h3>
      <ul className="space-y-0.5">
        {values.map((v) => {
          const picked = hasExactValue(filters, facet.infoType, v.value);
          const text = valueText(facet.infoType, v.name, v.value);
          return (
            <li key={v.value}>
              <button
                type="button"
                aria-pressed={picked}
                title={v.value}
                onClick={() =>
                  onChange(
                    picked
                      ? dropExactValue(filters, facet.infoType, v.value)
                      : addValue(filters, facet.infoType, v.value, true),
                  )
                }
                className={clsx(
                  "flex w-full items-center gap-2 rounded-md px-2 py-1 text-left text-sm transition",
                  picked ? "bg-brand-50 font-medium text-brand-600" : "hover:bg-soft",
                )}
              >
                <span className="flex size-4 shrink-0 items-center justify-center">
                  {picked && <Check className="size-3.5" aria-hidden />}
                </span>
                <span className="min-w-0 flex-1 truncate">{shorten(text, 40)}</span>
                <span className="shrink-0 text-xs tabular-nums text-muted">{formatFull(v.count)}</span>
              </button>
            </li>
          );
        })}
      </ul>
      {(hidden > 0 || all) && facet.values.length > SHOWN && (
        <button type="button" className="px-2 text-xs font-medium text-brand-600 hover:underline" onClick={() => setAll(!all)}>
          {all ? "Show fewer" : `Show ${hidden} more`}
        </button>
      )}
      {facet.more > 0 && all && <p className="px-2 text-xs text-muted">and {formatFull(facet.more)} rarer values</p>}
    </section>
  );
}

/**
 * Narrows the current result down by clicking: for each info type with few different values, the values the found
 * FDOs have, and how many have each. A click adds an exact condition, a second click takes it out again.
 */
export function FacetPanel({
  filters,
  search,
  onChange,
}: {
  filters: FilterSpec[];
  search: string;
  onChange: (filters: FilterSpec[]) => void;
}) {
  const { data, error, isPending, isFetching } = useQuery({
    queryKey: ["facets", filters, search],
    queryFn: ({ signal }) => api.facets(filters, search, signal),
    retry: false,
    placeholderData: (previous) => previous,
    staleTime: 60_000,
  });

  return (
    <aside aria-label="Narrow down by" aria-busy={isFetching} className="card space-y-4 p-4">
      <h2 className="font-semibold">Narrow down by</h2>
      {isPending && (
        <div className="space-y-3">
          <Skeleton className="h-4 w-24" />
          <Skeleton className="h-16" />
          <Skeleton className="h-16" />
        </div>
      )}
      {error && <p className="text-sm text-muted">The values could not be loaded.</p>}
      {data && (
        <div className={clsx("space-y-4 transition-opacity", isFetching && "opacity-60")}>
          {data.facets.length === 0 && (
            <p className="text-sm text-muted">
              {data.sample === 0
                ? "No FDOs, so nothing to narrow down."
                : "The found FDOs do not differ in an info type with few values."}
            </p>
          )}
          {data.facets.map((facet) => (
            <FacetBox key={facet.infoType} facet={facet} filters={filters} onChange={onChange} />
          ))}
          {data.facets.length > 0 && (
            <p className="border-t border-line pt-3 text-xs text-muted">
              {data.complete
                ? `Counted for all ${formatFull(data.sample)} found FDOs.`
                : `Counted for the first ${formatFull(data.sample)} found FDOs only, so the numbers can be lower than in the whole result.`}{" "}
              Only info types with few different values are listed.
            </p>
          )}
        </div>
      )}
    </aside>
  );
}
