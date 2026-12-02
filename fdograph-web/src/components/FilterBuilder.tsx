"use client";

import { useQuery } from "@tanstack/react-query";
import { Search, X } from "lucide-react";
import { useEffect, useState } from "react";
import { api, type FilterSpec } from "@/lib/api";
import { useWording } from "@/lib/expertise";
import { addValue, removeValue } from "@/lib/filters";
import { label, shorten } from "@/lib/format";
import { InfoTypePicker } from "./InfoTypePicker";
import { ValuePicker } from "./ValuePicker";

function TypeName({ pid }: { pid: string | null }) {
  const { data } = useQuery({
    queryKey: ["info-type", pid],
    queryFn: ({ signal }) => api.infoType(pid!, signal),
    enabled: pid !== null,
    staleTime: 10 * 60_000,
  });
  if (pid === null) return <>any value</>;
  return <>{label(data?.name, pid)}</>;
}

function Chips({ filters, onChange }: { filters: FilterSpec[]; onChange: (filters: FilterSpec[]) => void }) {
  return (
    <ul className="flex flex-wrap gap-2" aria-label="Active conditions">
      {filters.map((filter, index) => (
        <li key={`${filter.infoType}-${filter.exact}`} className="flex flex-wrap items-center gap-1 rounded-xl border border-brand-100 bg-brand-50/60 py-1 pl-3 pr-1.5 text-sm">
          <span className="font-medium">
            <TypeName pid={filter.infoType} />
          </span>
          <span className="text-muted">{filter.exact ? "is" : "contains"}</span>
          {filter.values.map((value, i) => (
            <span key={value} className="flex items-center gap-1">
              {i > 0 && <span className="text-xs text-muted">or</span>}
              <span className="chip bg-panel" title={value}>
                {shorten(value, 40)}
                <button
                  type="button"
                  aria-label={`Remove ${value}`}
                  className="rounded-full p-0.5 hover:bg-brand-100"
                  onClick={() => onChange(removeValue(filters, index, value))}
                >
                  <X className="size-3" aria-hidden />
                </button>
              </span>
            </span>
          ))}
        </li>
      ))}
    </ul>
  );
}

/**
 * Builds the filters of a search in two steps that name what a researcher is after: first the kind of information
 * (an info type from the list), then the value. Conditions all have to hold; values within one condition are
 * alternatives.
 */
export function FilterBuilder({
  filters,
  search,
  onChange,
  onSearch,
}: {
  filters: FilterSpec[];
  /** The fulltext query, empty for none. */
  search: string;
  onChange: (filters: FilterSpec[]) => void;
  onSearch: (search: string) => void;
}) {
  const wording = useWording();
  const [draft, setDraft] = useState<{ pid: string | null; name: string } | null>(null);
  const [text, setText] = useState(search);
  useEffect(() => setText(search), [search]);

  const finish = (pid: string | null, value: string, exact: boolean) => {
    onChange(addValue(filters, pid, value, exact));
  };
  const active = filters.length > 0 || search !== "";

  return (
    <div className="space-y-4">
      {active && (
        <div className="space-y-2">
          {search !== "" && (
            <p className="flex w-fit flex-wrap items-center gap-1 rounded-xl border border-brand-100 bg-brand-50/60 py-1 pl-3 pr-1.5 text-sm">
              <span className="font-medium">Text search</span>
              <span className="chip bg-panel" title={search}>
                {shorten(search, 50)}
                <button
                  type="button"
                  aria-label="Remove the text search"
                  className="rounded-full p-0.5 hover:bg-brand-100"
                  onClick={() => onSearch("")}
                >
                  <X className="size-3" aria-hidden />
                </button>
              </span>
            </p>
          )}
          {filters.length > 0 && <Chips filters={filters} onChange={onChange} />}
        </div>
      )}

      <div className="card space-y-3 p-4">
        <p className="text-sm font-medium">
          {!active
            ? wording({ standard: "Add a condition", guided: "What are you looking for?" })
            : wording({ standard: "Add another condition", guided: "Narrow it down further" })}
        </p>
        {draft === null ? (
          <div className="grid gap-3 md:grid-cols-[1fr_auto_1fr] md:items-center">
            <div>
              <p className="label mb-1.5">1. What kind of information?</p>
              <InfoTypePicker onPick={(pid, name) => setDraft({ pid, name })} />
            </div>

            <span className="hidden text-sm text-muted md:block">or</span>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                onSearch(text.trim());
              }}
            >
              <label className="label mb-1.5 block" htmlFor="fulltext">
                Search names and descriptions
              </label>
              <div className="flex gap-2">
                <input
                  id="fulltext"
                  className="input"
                  placeholder="e.g. spectroscopy, or indeon~1"
                  value={text}
                  onChange={(e) => setText(e.target.value)}
                />
                <button className="btn-ghost" type="submit" disabled={text.trim() === search}>
                  <Search className="size-4" aria-hidden /> Search
                </button>
              </div>
              <p className="mt-1 text-xs text-muted">
                Looks into names, alternative names and descriptions, best matches first. Quotes search a phrase,
                <code className="mx-1">~</code>allows typos.
              </p>
            </form>
          </div>
        ) : (
          <div>
            <div className="mb-1.5 flex items-center justify-between">
              <p className="label">
                2. Which <span className="normal-case text-ink">{draft.name}</span>?
              </p>
              <button type="button" className="text-xs font-medium text-brand-600 hover:underline" onClick={() => setDraft(null)}>
                Pick another info type
              </button>
            </div>
            <ValuePicker
              infoType={draft.pid!}
              onPick={(value, exact) => {
                finish(draft.pid, value, exact);
                setDraft(null);
              }}
            />
          </div>
        )}
      </div>
    </div>
  );
}