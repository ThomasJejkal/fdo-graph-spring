"use client";

import { useQuery } from "@tanstack/react-query";
import {
  ArrowRight,
  Boxes,
  Building2,
  FileStack,
  GitCompareArrows,
  Link2,
  Network,
  Search,
  Sparkles,
  User,
  Users,
} from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import clsx from "clsx";
import { api } from "@/lib/api";
import { useWording } from "@/lib/expertise";
import { ago, formatFull, label, orcidShort, percent, plural } from "@/lib/format";
import { link } from "@/lib/useUrlState";
import type { Overview } from "@/lib/schemas";
import { CountUp } from "./CountUp";
import { ErrorBox, Skeleton } from "./ui";

function Stat({ icon, value, name, note }: { icon: ReactNode; value: number; name: string; note?: string }) {
  return (
    <div className="card rise p-4">
      <div className="flex items-center gap-2 text-muted">
        {icon}
        <span className="label">{name}</span>
      </div>
      <div className="mt-2 text-3xl font-semibold tabular-nums tracking-tight">
        <CountUp value={value} />
      </div>
      {note && <p className="mt-1 text-xs text-muted">{note}</p>}
    </div>
  );
}

function Question({ href, icon, title, text }: { href: string; icon: ReactNode; title: string; text: string }) {
  return (
    <Link
      href={href}
      className="card group flex flex-col gap-2 p-5 transition hover:-translate-y-0.5 hover:border-brand-200 hover:shadow-md"
    >
      <span className="grid size-9 place-items-center rounded-lg bg-brand-50 text-brand-600">{icon}</span>
      <span className="font-medium">{title}</span>
      <span className="text-sm text-muted">{text}</span>
      <span className="mt-auto flex items-center gap-1 pt-2 text-sm font-medium text-brand-600">
        Start <ArrowRight className="size-4 transition group-hover:translate-x-0.5" aria-hidden />
      </span>
    </Link>
  );
}

function Bar({ value, max, tone }: { value: number; max: number; tone: string }) {
  return (
    <div className="h-2 w-full overflow-hidden rounded-full bg-soft">
      <div className={clsx("h-full rounded-full", tone)} style={{ width: `${Math.max(2, percent(value, max))}%` }} />
    </div>
  );
}

function Connectivity({ o }: { o: Overview }) {
  const wording = useWording();
  const notMapped = Math.max(0, o.infoTypes - o.mappedInfoTypes);
  const typeShare = percent(o.mappedInfoTypes, o.infoTypes);
  const useShare = percent(o.mappedTypeUses, o.typeUses);
  return (
    <section className="card rise p-5" aria-labelledby="connectivity">
      <h2 id="connectivity" className="font-semibold">
        {wording({ standard: "How well is it connected?", guided: "Can I ask across projects?" })}
      </h2>
      <p className="mt-1 text-sm text-muted">
        {wording({
          standard: "Info types that are mapped to shared vocabularies can be queried together.",
          guided:
            "Different communities name the same thing differently. Mappings connect these names, so one question finds all of them.",
        })}
      </p>
      <div className="mt-5 flex flex-wrap items-baseline gap-x-2">
        <span className="text-5xl font-semibold tabular-nums tracking-tight text-mapped">{formatFull(o.mappedInfoTypes)}</span>
        <span className="text-xl text-muted tabular-nums">of {formatFull(o.infoTypes)}</span>
      </div>
      <p className="mt-1 text-sm text-muted">info types in use are mapped to a shared vocabulary.</p>
      <div
        className="mt-3 flex h-3 overflow-hidden rounded-full bg-amber-100 dark:bg-amber-900/40"
        role="img"
        aria-label={`${o.mappedInfoTypes} of ${o.infoTypes} info types in use are mapped`}
      >
        <div className="bg-mapped" style={{ width: `${typeShare}%` }} />
      </div>
      <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
        <div>
          <dt className="label">Mapped</dt>
          <dd className="font-semibold tabular-nums">{formatFull(o.mappedInfoTypes)}</dd>
        </div>
        <div>
          <dt className="label">Not mapped yet</dt>
          <dd className="font-semibold tabular-nums text-amber-700 dark:text-amber-400">{formatFull(notMapped)}</dd>
        </div>
      </dl>
      <ul className="mt-4 space-y-1.5 text-xs text-muted">
        <li>
          The mapped ones are the more popular: they make up <strong className="text-ink">{useShare}%</strong> of all
          attribute entries in FDOs ({formatFull(o.mappedTypeUses)} of {formatFull(o.typeUses)}).
        </li>
        {o.mappingClusters > 0 && (
          <li>
            {wording({
              standard: `Mappings link terms into ${formatFull(o.mappingClusters)} ${plural(o.mappingClusters, "set")}; a search for one term finds FDOs using any other term of its set.`,
              guided: `Terms that are mapped to each other form a set, and a search for one finds FDOs using any of the others. There ${o.mappingClusters === 1 ? "is" : "are"} ${formatFull(o.mappingClusters)} such ${plural(o.mappingClusters, "set")}.`,
            })}
            {o.largestCluster > 1 && <> The largest links {formatFull(o.largestCluster)} terms.</>}
          </li>
        )}
      </ul>
    </section>
  );
}
function TopInfoTypes({ o }: { o: Overview }) {
  const max = Math.max(1, ...o.topInfoTypes.map((t) => t.fdoCount));
  return (
    <section className="card rise p-5" aria-labelledby="top-types">
      <div className="flex items-baseline justify-between">
        <h2 id="top-types" className="font-semibold">
          Most used info types
        </h2>
        <Link href="/info-types" className="text-sm font-medium text-brand-600 hover:underline">
          All {formatFull(o.infoTypes)}
        </Link>
      </div>
      <ul className="mt-4 space-y-3">
        {o.topInfoTypes.map((t) => (
          <li key={t.pid}>
            <Link href={link.infoType(t.pid)} className="group block">
              <div className="mb-1 flex items-center justify-between gap-3 text-sm">
                <span className="truncate font-medium group-hover:text-brand-600">{t.name}</span>
                <span className="flex shrink-0 items-center gap-2 tabular-nums text-muted">
                  {formatFull(t.fdoCount)}
                  <span
                    className={clsx("size-2 rounded-full", t.mapped ? "bg-mapped" : "bg-unmapped")}
                    title={t.mapped ? "mapped" : "not mapped"}
                  />
                </span>
              </div>
              <Bar value={t.fdoCount} max={max} tone={t.mapped ? "bg-mapped/80" : "bg-unmapped/80"} />
            </Link>
          </li>
        ))}
      </ul>
      <p className="mt-4 flex gap-4 text-xs text-muted">
        <span className="flex items-center gap-1.5">
          <span className="size-2 rounded-full bg-mapped" /> mapped
        </span>
        <span className="flex items-center gap-1.5">
          <span className="size-2 rounded-full bg-unmapped" /> not mapped
        </span>
      </p>
    </section>
  );
}

function Who({ o }: { o: Overview }) {
  const items = [
    ...o.topOrganizations.slice(0, 4).map((e) => ({ e, count: e.memberCount, unit: "people" })),
    ...o.topPeople.slice(0, 4).map((e) => ({ e, count: e.fdoCount, unit: "FDOs" })),
  ];
  return (
    <section className="card rise p-5" aria-labelledby="who">
      <div className="flex items-baseline justify-between">
        <h2 id="who" className="font-semibold">
          Who is in the graph
        </h2>
        <Link href="/people" className="text-sm font-medium text-brand-600 hover:underline">
          Browse
        </Link>
      </div>
      <p className="mt-1 text-sm text-muted">
        {formatFull(o.people)} {plural(o.people, "person", "people")} in {formatFull(o.organizations)}{" "}
        {plural(o.organizations, "organization")}.
      </p>
      <ul className="mt-3 divide-y divide-line">
        {items.map(({ e, count, unit }) => (
          <li key={e.id}>
            <Link href={link.entity(e.id)} className="flex items-center gap-3 py-2 text-sm hover:text-brand-600">
              {e.kind === "organization" ? (
                <Building2 className="size-4 shrink-0 text-muted" aria-hidden />
              ) : (
                <User className="size-4 shrink-0 text-muted" aria-hidden />
              )}
              <span className="min-w-0 flex-1 truncate">{label(e.name, orcidShort(e.id))}</span>
              {count !== null && (
                <span className="shrink-0 tabular-nums text-muted">
                  {formatFull(count)} {unit}
                </span>
              )}
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

function Ahead({ o }: { o: Overview }) {
  const notMapped = o.infoTypes - o.mappedInfoTypes;
  const topUnmapped = o.topInfoTypes.filter((t) => !t.mapped);
  return (
    <section className="card rise border-dashed p-5" aria-labelledby="ahead">
      <h2 id="ahead" className="flex items-center gap-2 font-semibold">
        <Sparkles className="size-4 text-brand-600" aria-hidden /> What to expect next
      </h2>
      <ul className="mt-3 space-y-2 text-sm text-muted">
        <li>
          The graph keeps growing as more repositories are harvested. Searches use the shared mappings, so new FDOs
          show up without changing your question.
        </li>
        {notMapped > 0 && (
          <li>
            <strong className="text-ink">{formatFull(notMapped)}</strong> info {plural(notMapped, "type is", "types are")}{" "}
            not mapped yet
            {topUnmapped.length > 0 && <>, among them {topUnmapped.map((t) => t.name).slice(0, 2).join(" and ")}</>}.
            Each new mapping makes more FDOs comparable.
          </li>
        )}
        <li>
          {formatFull(o.fdoReferences)} {plural(o.fdoReferences, "reference")} between FDOs already link related records,
          for example data to its metadata.
        </li>
      </ul>
    </section>
  );
}

export function Splash() {
  const wording = useWording();
  const { data, error, refetch, isPending } = useQuery({
    queryKey: ["overview"],
    queryFn: ({ signal }) => api.overview(signal),
    staleTime: 5 * 60_000,
  });

  return (
    <div className="space-y-10">
      <section className="rise pt-4 text-center">
        <p className="mx-auto mb-3 w-fit rounded-full bg-brand-50 px-3 py-1 text-xs font-medium text-brand-700">
          FAIR Digital Objects, connected
        </p>
        <h1 className="mx-auto max-w-3xl text-balance text-4xl font-semibold tracking-tight sm:text-5xl">
          {isPending ? (
            "Ask the graph a question"
          ) : data ? (
            <>
              <span className="text-brand-600">
                <CountUp value={data.fdos} compact={false} />
              </span>{" "}
              {plural(data.fdos, "digital object")}, one place to ask
            </>
          ) : (
            "Ask the graph a question"
          )}
        </h1>
        <p className="mx-auto mt-4 max-w-2xl text-pretty text-lg text-muted">
          {wording({
            standard: "Find FDOs by who made them, what they describe and how they are typed, across repositories.",
            guided:
              "Who created this data? Which datasets describe a method? Start with a question; the graph does the searching across repositories.",
          })}
        </p>
      </section>

      <section aria-label="Questions you can ask" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Question
          href="/people"
          icon={<Users className="size-5" aria-hidden />}
          title="Who made it?"
          text="FDOs of a person or an organization, with all the organizations below it."
        />
        <Question
          href="/fdos"
          icon={<Search className="size-5" aria-hidden />}
          title="Find by a property"
          text="Pick an info type and a value from a list, and see every FDO that has it."
        />
        <Question
          href="/info-types"
          icon={<Boxes className="size-5" aria-hidden />}
          title="What is described?"
          text="See which info types are used, which values they take and how they relate."
        />
        <Question
          href="/interoperability"
          icon={<GitCompareArrows className="size-5" aria-hidden />}
          title="What should I use?"
          text="Info types that connect your FDOs to the most others."
        />
      </section>

      {error && <ErrorBox error={error} retry={() => void refetch()} />}

      {isPending && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" aria-busy>
          {Array.from({ length: 4 }, (_, i) => (
            <Skeleton key={i} className="h-28" />
          ))}
        </div>
      )}

      {data && (
        <>
          <section aria-label="Graph contents" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Stat icon={<FileStack className="size-4" aria-hidden />} value={data.fdos} name="FDOs" />
            <Stat
              icon={<Boxes className="size-4" aria-hidden />}
              value={data.infoTypes}
              name="Info types in use"
              note={`${formatFull(data.mappedInfoTypes)} mapped`}
            />
            <Stat
              icon={<Users className="size-4" aria-hidden />}
              value={data.people}
              name="People"
              note={`${formatFull(data.organizations)} organizations`}
            />
            <Stat
              icon={<Network className="size-4" aria-hidden />}
              value={data.mappings}
              name="Mappings"
              note={`${formatFull(data.properties)} shared terms`}
            />
          </section>

          <div className="grid gap-4 lg:grid-cols-2">
            <Connectivity o={data} />
            <TopInfoTypes o={data} />
          </div>
          <div className="grid gap-4 lg:grid-cols-2">
            <Who o={data} />
            <div className="space-y-4">
              <Ahead o={data} />
              <section className="card rise p-5">
                <h2 className="flex items-center gap-2 font-semibold">
                  <Link2 className="size-4 text-muted" aria-hidden /> In the graph
                </h2>
                <ul className="mt-3 grid grid-cols-2 gap-x-6 gap-y-1.5 text-sm">
                  {data.relationships.slice(0, 8).map((r) => (
                    <li key={r.type} className="flex justify-between gap-2">
                      <span className="truncate font-mono text-xs text-muted">{r.type}</span>
                      <span className="tabular-nums">{formatFull(r.count)}</span>
                    </li>
                  ))}
                </ul>
              </section>
            </div>
          </div>
          <p className="text-center text-xs text-muted">Counted {ago(data.computedAt)}.</p>
        </>
      )}
    </div>
  );
}
