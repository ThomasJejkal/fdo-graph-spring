"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowLeft, Building2, ExternalLink, User } from "lucide-react";
import Link from "next/link";
import { useMemo } from "react";
import { api } from "@/lib/api";
import { useExpertise } from "@/lib/expertise";
import { formatFull, label, orcidShort, plural } from "@/lib/format";
import { intParam, link, useUrlState } from "@/lib/useUrlState";
import { EntityRow } from "./PeoplePage";
import { FdoResults } from "./FdoResults";
import { Badge, Empty, ErrorBox, PageHeader, Pager, Skeleton } from "./ui";
import { ViewSwitch, useView } from "./ViewSwitch";

const PAGE = 24;

export function EntityDetailPage() {
  const url = useUrlState();
  const { level } = useExpertise();
  const id = url.get("id");
  const role = url.get("role");
  const skip = intParam(url.get("skip"), 0);
  const [view, setView] = useView(["cards", "table", "raw"]);

  const detail = useQuery({
    queryKey: ["entity", id],
    queryFn: ({ signal }) => api.entity(id, signal),
    enabled: id !== "",
  });
  const fdos = useQuery({
    queryKey: ["entity-fdos", id, role, skip],
    queryFn: ({ signal }) => api.entityFdos(id, role || undefined, skip, PAGE, signal),
    enabled: id !== "",
    placeholderData: (previous) => previous,
  });

  const organization = detail.data?.entity.kind === "organization";
  const external = useMemo(() => (id.startsWith("http") ? id : undefined), [id]);

  if (!id) return <Empty title="No person or organization chosen" />;
  if (detail.error) return <ErrorBox error={detail.error} retry={() => void detail.refetch()} />;
  if (detail.isPending) return <Skeleton className="h-64" />;
  const { entity, roles, affiliations, parents, members, children, childCount } = detail.data;
  const Icon = organization ? Building2 : User;

  return (
    <>
      <Link href="/people" className="mb-4 inline-flex items-center gap-1 text-sm text-muted hover:text-ink">
        <ArrowLeft className="size-4" aria-hidden /> People &amp; organizations
      </Link>
      <PageHeader
        title={label(entity.name, orcidShort(entity.id))}
        lead={
          <span className="flex flex-wrap items-center gap-2">
            <Badge tone="brand">
              <Icon className="mr-1 size-3" aria-hidden />
              {organization ? "organization" : "person"}
            </Badge>
            {external && (
              <a href={external} target="_blank" rel="noreferrer noopener" className="inline-flex items-center gap-1 font-mono text-xs hover:text-brand-600">
                {orcidShort(entity.id)} <ExternalLink className="size-3" aria-hidden />
              </a>
            )}
          </span>
        }
      />

      {entity.description && <p className="-mt-3 mb-6 max-w-3xl text-sm text-muted">{entity.description}</p>}

      <div className="grid gap-8 lg:grid-cols-[1fr_20rem]">
        <section className="space-y-4" aria-labelledby="fdos">
          <div className="flex flex-wrap items-end justify-between gap-3">
            <div>
              <h2 id="fdos" className="font-semibold">
                {fdos.data ? (
                  <>
                    {fdos.data.exact ? formatFull(fdos.data.total) : `${formatFull(fdos.data.total)}+`}{" "}
                    {plural(fdos.data.total, "FDO")}
                  </>
                ) : (
                  "FDOs"
                )}
              </h2>
              {organization && (
                <p className="text-sm text-muted">
                  Including those of {entity.memberCount !== null ? formatFull(entity.memberCount) : "its"} affiliated{" "}
                  {entity.memberCount === 1 ? "person" : "people"} and of organizations below it.
                </p>
              )}
            </div>
            <ViewSwitch view={view} onChange={setView} allowed={["cards", "table", "raw"]} />
          </div>

          {roles.length > 1 && (
            <div className="flex flex-wrap gap-2" role="group" aria-label="Role">
              <button type="button" className={role === "" ? "chip bg-ink text-surface" : "chip"} onClick={() => url.update({ role: null, skip: null })}>
                Any role
              </button>
              {roles.map((r) => (
                <button
                  key={r.infoType}
                  type="button"
                  title={level === "expert" ? r.infoType : undefined}
                  className={role === r.infoType ? "chip bg-ink text-surface" : "chip"}
                  onClick={() => url.update({ role: r.infoType, skip: null })}
                >
                  {label(r.infoTypeName, r.infoType)} · {formatFull(r.fdoCount)}
                </button>
              ))}
            </div>
          )}

          {fdos.error && <ErrorBox error={fdos.error} retry={() => void fdos.refetch()} />}
          {fdos.data && fdos.data.items.length === 0 && (
            <Empty title="No FDOs">Nothing in the graph carries {label(entity.name, orcidShort(entity.id))}.</Empty>
          )}
          {fdos.data && fdos.data.items.length > 0 && (
            <>
              <FdoResults pids={fdos.data.items} view={view} columns={role ? [role] : []} />
              <Pager
                skip={skip}
                limit={PAGE}
                shown={fdos.data.items.length}
                total={fdos.data.total}
                exact={fdos.data.exact}
                onChange={(next) => url.update({ skip: next ? String(next) : null })}
              />
            </>
          )}
        </section>

        <aside className="space-y-6" aria-label="Related">
          {affiliations.length > 0 && <Related title="Affiliated with" items={affiliations} />}
          {parents.length > 0 && <Related title="Part of" items={parents} />}
          {children.length > 0 && (
            <Related title={`Organizations below (${formatFull(childCount)})`} items={children} />
          )}
          {members.length > 0 && (
            <Related
              title={`People${entity.memberCount !== null && entity.memberCount > members.length ? ` (${formatFull(entity.memberCount)}, first ${members.length})` : ""}`}
              items={members}
            />
          )}
        </aside>
      </div>
    </>
  );
}

function Related({ title, items }: { title: string; items: Parameters<typeof EntityRow>[0]["entity"][] }) {
  return (
    <section>
      <h2 className="label mb-2">{title}</h2>
      <ul className="space-y-2">
        {items.map((e) => (
          <EntityRow key={e.id} entity={e} />
        ))}
      </ul>
    </section>
  );
}
