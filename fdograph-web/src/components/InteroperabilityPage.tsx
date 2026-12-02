"use client";

import { useQuery } from "@tanstack/react-query";
import { CheckCircle2, CircleDashed } from "lucide-react";
import Link from "next/link";
import { api } from "@/lib/api";
import { useExpertise, useWording } from "@/lib/expertise";
import { formatFull, label, plural } from "@/lib/format";
import type { InfoTypeSummary } from "@/lib/schemas";
import { link } from "@/lib/useUrlState";
import { Empty, ErrorBox, ExportCsv, Mono, PageHeader, Skeleton } from "./ui";

const csv = (items: InfoTypeSummary[], mapped: boolean) =>
  items.map((t) => [t.pid, t.name, t.fdoCount, t.distinctValues, t.mappings, t.subsumes, mapped ? "mapped" : "not mapped"]);
const CSV_HEADER = ["PID", "Name", "FDOs", "Different values", "Mappings", "Subsumes", "Status"];

function Row({ type, tone }: { type: InfoTypeSummary; tone: "good" | "gap" }) {
  const { level } = useExpertise();
  return (
    <li>
      <Link href={link.infoType(type.pid)} className="flex items-center gap-3 px-4 py-3 hover:bg-soft">
        {tone === "good" ? (
          <CheckCircle2 className="size-5 shrink-0 text-mapped" aria-hidden />
        ) : (
          <CircleDashed className="size-5 shrink-0 text-unmapped" aria-hidden />
        )}
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{label(type.name, type.pid)}</span>
          {level === "expert" && <Mono>{type.pid}</Mono>}
          {tone === "good" && (
            <span className="block text-xs text-muted">
              {type.mappings} {plural(type.mappings, "mapping")}
              {type.subsumes > 0 && `, covers ${type.subsumes} narrower ${plural(type.subsumes, "type")}`}
            </span>
          )}
        </span>
        <span className="shrink-0 text-sm tabular-nums text-muted">{formatFull(type.fdoCount)} FDOs</span>
      </Link>
    </li>
  );
}

export function InteroperabilityPage() {
  const wording = useWording();
  const good = useQuery({
    queryKey: ["interop", "mapped"],
    queryFn: ({ signal }) => api.infoTypes({ kind: "info-type", mapped: true, used: true, sort: "usage", limit: 15 }, signal),
  });
  const gaps = useQuery({
    queryKey: ["interop", "gaps"],
    queryFn: ({ signal }) => api.infoTypes({ kind: "info-type", mapped: false, used: true, sort: "usage", limit: 15 }, signal),
  });

  return (
    <>
      <PageHeader
        title="Interoperability"
        lead={wording({
          standard: "Info types with mappings to shared vocabularies are found together with equivalent ones. Prefer them.",
          guided:
            "If you describe your data with a well-connected info type, others find it even when they search with a different name. These are the best choices today, and the popular ones that are not connected yet.",
        })}
      />
      <div className="grid gap-6 lg:grid-cols-2">
        <section aria-labelledby="good">
          <div className="mb-1 flex items-center justify-between gap-2">
            <h2 id="good" className="font-semibold">Use these</h2>
            {good.data && good.data.items.length > 0 && (
              <ExportCsv filename="interoperability-use-these" header={CSV_HEADER} rows={() => csv(good.data.items, true)} />
            )}
          </div>
          <p className="mb-3 text-sm text-muted">Mapped and in use, the ones used by the most FDOs first.</p>
          {good.error && <ErrorBox error={good.error} retry={() => void good.refetch()} />}
          {good.isPending && <Skeleton className="h-64" />}
          {good.data && good.data.items.length === 0 && <Empty title="Nothing is mapped yet" />}
          {good.data && good.data.items.length > 0 && (
            <ul className="card divide-y divide-line">
              {good.data.items.map((t) => (
                <Row key={t.pid} type={t} tone="good" />
              ))}
            </ul>
          )}
        </section>
        <section aria-labelledby="gaps">
          <div className="mb-1 flex items-center justify-between gap-2">
            <h2 id="gaps" className="font-semibold">Worth mapping next</h2>
            {gaps.data && gaps.data.items.length > 0 && (
              <ExportCsv filename="interoperability-worth-mapping" header={CSV_HEADER} rows={() => csv(gaps.data.items, false)} />
            )}
          </div>
          <p className="mb-3 text-sm text-muted">Widely used, but not connected to anything.</p>
          {gaps.error && <ErrorBox error={gaps.error} retry={() => void gaps.refetch()} />}
          {gaps.isPending && <Skeleton className="h-64" />}
          {gaps.data && gaps.data.items.length === 0 && <Empty title="Every used info type is mapped" />}
          {gaps.data && gaps.data.items.length > 0 && (
            <ul className="card divide-y divide-line">
              {gaps.data.items.map((t) => (
                <Row key={t.pid} type={t} tone="gap" />
              ))}
            </ul>
          )}
        </section>
      </div>
    </>
  );
}
