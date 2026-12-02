"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import clsx from "clsx";
import { useEffect, useState } from "react";
import { api, type InfoTypeQuery, type InfoTypeSort } from "@/lib/api";
import type { InfoTypeSummary } from "@/lib/schemas";
import { useExpertise, useWording } from "@/lib/expertise";
import { formatFull, label, shorten } from "@/lib/format";
import { useDebounced } from "@/lib/useDebounced";
import { intParam, link, useUrlState } from "@/lib/useUrlState";
import { KindBadge } from "./FdoResults";
import { Badge, Empty, ErrorBox, ExportCsv, Mono, PageHeader, Pager, Skeleton } from "./ui";

const PAGE = 40;

const SORTS: { id: InfoTypeSort; label: string }[] = [
  { id: "usage", label: "Most used" },
  { id: "mappings", label: "Most mapped" },
  { id: "name", label: "Name" },
];

const INFO_TYPE_HEADER = ["PID", "Name", "Kind", "Description", "FDOs", "Different values", "Mappings", "Subsumes", "Subsumed by"];
const infoTypeRow = (t: InfoTypeSummary) => [t.pid, t.name, t.kind, t.description, t.fdoCount, t.distinctValues, t.mappings, t.subsumes, t.subsumedBy];

function Toggle({ on, onClick, children }: { on: boolean; onClick: () => void; children: string }) {
  return (
    <button
      type="button"
      aria-pressed={on}
      onClick={onClick}
      className={clsx("chip px-3 py-1.5 text-sm", on ? "bg-ink text-surface" : "hover:bg-brand-100")}
    >
      {children}
    </button>
  );
}

export function InfoTypesPage() {
  const url = useUrlState();
  const wording = useWording();
  const { level } = useExpertise();
  const [text, setText] = useState(url.get("q"));
  const q = useDebounced(text, 250).trim();
  const kind = url.get("kind");
  const mapped = url.get("mapped");
  const used = url.get("used");
  const sort = (SORTS.find((s) => s.id === url.get("sort"))?.id ?? "usage") as InfoTypeSort;
  const skip = intParam(url.get("skip"), 0);

  useEffect(() => {
    if (q !== url.get("q")) url.update({ q, skip: null });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [q]);

  const query = {
    q,
    kind: kind === "info-type" || kind === "property" ? kind : undefined,
    mapped: mapped ? mapped === "true" : undefined,
    used: used ? used === "true" : undefined,
    sort,
  } satisfies InfoTypeQuery;
  const { data, error, refetch, isPending } = useQuery({
    queryKey: ["info-types", q, kind, mapped, used, sort, skip],
    queryFn: ({ signal }) => api.infoTypes({ ...query, skip, limit: PAGE }, signal),
    placeholderData: (previous) => previous,
  });
  const flip = (key: string, current: string, value: string) => url.update({ [key]: current === value ? null : value, skip: null });

  return (
    <>
      <PageHeader
        title="Info types"
        lead={wording({
          standard: "The attributes FDOs are described with, how often they are used, and how they are mapped.",
          guided:
            "Info types are the questions an FDO answers: its license, its creator, its method. See which ones exist, and which values people filled in.",
        })}
      />
      <div className="mb-5 space-y-3">
        <input
          className="input max-w-xl"
          type="search"
          aria-label="Search info types"
          placeholder="Search by name, description or PID"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
        <div className="flex flex-wrap items-center gap-2">
          <Toggle on={kind === "info-type"} onClick={() => flip("kind", kind, "info-type")}>Info types</Toggle>
          <Toggle on={kind === "property"} onClick={() => flip("kind", kind, "property")}>Shared terms</Toggle>
          <span className="mx-1 h-5 w-px bg-line" aria-hidden />
          <Toggle on={mapped === "true"} onClick={() => flip("mapped", mapped, "true")}>Mapped</Toggle>
          <Toggle on={mapped === "false"} onClick={() => flip("mapped", mapped, "false")}>Not mapped</Toggle>
          <span className="mx-1 h-5 w-px bg-line" aria-hidden />
          <Toggle on={used === "true"} onClick={() => flip("used", used, "true")}>In use</Toggle>
          <label className="ml-auto flex items-center gap-2 text-sm text-muted">
            Sort by
            <select
              className="input w-auto py-1.5"
              value={sort}
              onChange={(e) => url.update({ sort: e.target.value === "usage" ? null : e.target.value, skip: null })}
            >
              {SORTS.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.label}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>

      {error && <ErrorBox error={error} retry={() => void refetch()} />}
      {isPending && <Skeleton className="h-64" />}
      {data && data.items.length === 0 && <Empty title="No info type matches">Loosen a filter or the search text.</Empty>}
      {data && data.items.length > 0 && (
        <>
          <div className="mb-2 flex items-center justify-between gap-3">
            <p className="text-sm text-muted">{formatFull(data.total)} found</p>
            <ExportCsv
              filename="info-types"
              title="Download all matching info types as a CSV file"
              header={INFO_TYPE_HEADER}
              rows={async () => {
                const rows: InfoTypeSummary[] = [];
                const wanted = { ...query, skip: 0, limit: 1000 } satisfies InfoTypeQuery;
                for (let skipped = 0; skipped < 20_000; skipped += wanted.limit) {
                  const chunk = await api.infoTypes({ ...wanted, skip: skipped });
                  rows.push(...chunk.items);
                  if (chunk.items.length < wanted.limit) break;
                }
                return rows.map(infoTypeRow);
              }}
            />
          </div>
          <div className="card divide-y divide-line">
            {data.items.map((t) => (
              <Link
                key={t.pid}
                href={link.infoType(t.pid)}
                className="flex items-center gap-4 px-4 py-3 transition hover:bg-soft"
              >
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-medium">{label(t.name, t.pid)}</span>
                    <KindBadge kind={t.kind} />
                    {t.mappings > 0 ? <Badge tone="teal">mapped ×{t.mappings}</Badge> : t.fdoCount > 0 && <Badge tone="amber">not mapped</Badge>}
                  </div>
                  {t.description && level !== "expert" && (
                    <p className="mt-0.5 truncate text-sm text-muted">{shorten(t.description, 140)}</p>
                  )}
                  {(level === "expert" || !t.name) && <Mono>{t.pid}</Mono>}
                </div>
                <div className="shrink-0 text-right text-sm tabular-nums">
                  {t.fdoCount > 0 ? (
                    <>
                      <div className="font-medium">{formatFull(t.fdoCount)} FDOs</div>
                      <div className="text-xs text-muted">{formatFull(t.distinctValues)} values</div>
                    </>
                  ) : (
                    <span className="text-muted">unused</span>
                  )}
                </div>
              </Link>
            ))}
          </div>
          <Pager
            skip={skip}
            limit={PAGE}
            shown={data.items.length}
            total={data.total}
            exact={data.exact}
            onChange={(next) => url.update({ skip: next ? String(next) : null })}
          />
        </>
      )}
    </>
  );
}
