"use client";

import { useQuery } from "@tanstack/react-query";
import { Building2, User } from "lucide-react";
import Link from "next/link";
import clsx from "clsx";
import { api } from "@/lib/api";
import { useWording } from "@/lib/expertise";
import { formatFull, label, orcidShort, plural } from "@/lib/format";
import type { Entity } from "@/lib/schemas";
import { useDebounced } from "@/lib/useDebounced";
import { link, useUrlState } from "@/lib/useUrlState";
import { useEffect, useState } from "react";
import { Empty, ErrorBox, ExportCsv, PageHeader, Skeleton } from "./ui";

const KINDS = [
  { id: "", label: "Both" },
  { id: "person", label: "People" },
  { id: "organization", label: "Organizations" },
] as const;

export function EntityRow({ entity }: { entity: Entity }) {
  const Icon = entity.kind === "organization" ? Building2 : User;
  return (
    <li>
      <Link
        href={link.entity(entity.id)}
        className="card flex items-center gap-4 p-4 transition hover:border-brand-200 hover:shadow-md"
      >
        <span className="grid size-10 shrink-0 place-items-center rounded-full bg-brand-50 text-brand-600">
          <Icon className="size-5" aria-hidden />
        </span>
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{label(entity.name, orcidShort(entity.id))}</span>
          <span className="block truncate font-mono text-xs text-muted">{orcidShort(entity.id)}</span>
          {entity.description && <span className="mt-0.5 block truncate text-sm text-muted">{entity.description}</span>}
        </span>
        <span className="shrink-0 text-right text-sm tabular-nums text-muted">
          {entity.fdoCount !== null && (
            <span className="block">
              {formatFull(entity.fdoCount)} {plural(entity.fdoCount, "FDO")}
            </span>
          )}
          {entity.memberCount !== null && (
            <span className="block">
              {formatFull(entity.memberCount)} {plural(entity.memberCount, "person", "people")}
            </span>
          )}
        </span>
      </Link>
    </li>
  );
}

export function PeoplePage() {
  const url = useUrlState();
  const wording = useWording();
  const [text, setText] = useState(url.get("q"));
  const q = useDebounced(text, 300).trim();
  const kind = url.get("kind");

  useEffect(() => {
    if (q !== url.get("q")) url.update({ q });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [q]);

  const { data, error, isFetching, refetch } = useQuery({
    queryKey: ["entities", q, kind],
    queryFn: ({ signal }) => api.entities(q, kind === "person" || kind === "organization" ? kind : undefined, 0, 25, signal),
    enabled: q !== "",
    placeholderData: (previous) => previous,
  });

  return (
    <>
      <PageHeader
        title="People & organizations"
        lead={wording({
          standard: "Look up an ORCID, a ROR ID or a name, and see their FDOs.",
          guided:
            "Who created the data you need? Type a name, or paste an ORCID or ROR link. For an organization you also get the FDOs of its institutes and departments.",
        })}
      />
      <div className="mb-6 flex flex-wrap gap-3">
        <input
          className="input max-w-xl flex-1"
          type="search"
          aria-label="Name, ORCID or ROR ID"
          placeholder="e.g. “Joshua Heck”, 0000-0001-8895-1289 or “Helmholtz”"
          value={text}
          onChange={(e) => setText(e.target.value)}
          autoFocus
        />
        <div role="radiogroup" aria-label="Kind" className="flex rounded-lg border border-line bg-panel p-0.5">
          {KINDS.map((k) => (
            <button
              key={k.id}
              type="button"
              role="radio"
              aria-checked={kind === k.id}
              onClick={() => url.update({ kind: k.id })}
              className={clsx(
                "rounded-md px-3 py-1.5 text-sm font-medium",
                kind === k.id ? "bg-ink text-surface" : "text-muted hover:text-ink",
              )}
            >
              {k.label}
            </button>
          ))}
        </div>
      </div>

      {error && <ErrorBox error={error} retry={() => void refetch()} />}
      {q === "" && (
        <Empty title="Start typing to search">
          Names come from ORCID and ROR records. Matches are ranked, so a part of a name is enough.
        </Empty>
      )}
      {q !== "" && isFetching && !data && <Skeleton className="h-24" />}
      {q !== "" && data && data.length === 0 && !isFetching && (
        <Empty title={`Nobody found for “${q}”`}>Try a part of the name, or the identifier.</Empty>
      )}
      {data && data.length > 0 && (
        <div className="space-y-2">
          <div className="flex justify-end">
            <ExportCsv
              filename="people-and-organizations"
              header={["ID", "Kind", "Name", "Description", "FDOs", "People"]}
              rows={() => data.map((e) => [e.id, e.kind, e.name, e.description, e.fdoCount, e.memberCount])}
            />
          </div>
          <ul className="space-y-3" aria-busy={isFetching}>
            {data.map((entity) => (
              <EntityRow key={entity.id} entity={entity} />
            ))}
          </ul>
        </div>
      )}
    </>
  );
}
