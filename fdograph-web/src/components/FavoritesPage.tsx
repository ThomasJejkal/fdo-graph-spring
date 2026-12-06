"use client";

import { GitCompareArrows, Heart, HeartOff } from "lucide-react";
import Link from "next/link";
import { useMemo, useState } from "react";
import { MAX_COMPARE } from "@/lib/compare";
import { useFavorites } from "@/lib/favorites";
import { MAX_FAVORITES } from "@/lib/favoritesStore";
import { plural } from "@/lib/format";
import { intParam, link, useUrlState } from "@/lib/useUrlState";
import { FdoResults, type Selection } from "./FdoResults";
import { Callout, Empty, PageHeader, Pager } from "./ui";
import { ViewSwitch, useView } from "./ViewSwitch";

const PAGE = 24;

/** The favorite FDOs, kept in the browser. They can be looked at, removed, and compared. */
export function FavoritesPage() {
  const url = useUrlState();
  const favorites = useFavorites();
  const [view, setView] = useView();
  const [chosen, setChosen] = useState<ReadonlySet<string>>(new Set());
  const [confirmClear, setConfirmClear] = useState(false);
  const skip = Math.min(intParam(url.get("skip"), 0), Math.max(0, favorites.pids.length - 1));
  const shown = useMemo(() => favorites.pids.slice(skip, skip + PAGE), [favorites.pids, skip]);

  // only what is still a favorite counts as chosen
  const picked = favorites.pids.filter((p) => chosen.has(p));
  const selection: Selection = {
    selected: new Set(picked),
    toggle: (pid) => {
      const next = new Set(picked);
      if (!next.delete(pid)) next.add(pid);
      setChosen(next);
    },
    full: false,
  };
  const allOnPage = shown.length > 0 && shown.every((p) => chosen.has(p));
  const canCompare = picked.length >= 2 && picked.length <= MAX_COMPARE;

  const toPage = (next: number) => url.update({ skip: next ? String(next) : null });
  const removePicked = () => {
    favorites.remove(picked);
    setChosen(new Set());
  };

  return (
    <>
      <PageHeader
        title="Favorite FDOs"
        lead="Your own list of FDOs. It is kept in this browser, so it is still here the next time you come back. Add FDOs with the heart in the search results and on their pages."
        actions={favorites.pids.length > 0 ? <ViewSwitch view={view} onChange={setView} /> : undefined}
      />
      {!favorites.ready ? null : favorites.pids.length === 0 ? (
        <Empty title="No favorites yet">
          Mark FDOs with the <Heart className="inline size-4 align-text-bottom text-rose-500" aria-hidden /> under{" "}
          <Link href="/fdos" className="text-brand-600 hover:underline">
            Find FDOs
          </Link>
          , one by one or all that match a search.
        </Empty>
      ) : (
        <div className="space-y-4">
          <div
            role="region"
            aria-label="Actions on favorites"
            className="card flex flex-wrap items-center justify-between gap-3 px-4 py-3"
          >
            <div className="flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
              <span>
                <strong className="tabular-nums">{favorites.pids.length.toLocaleString("en")}</strong>{" "}
                {plural(favorites.pids.length, "favorite")}
              </span>
              <label className="flex cursor-pointer items-center gap-2 text-muted">
                <input
                  type="checkbox"
                  className="size-4 accent-brand-600"
                  checked={allOnPage}
                  onChange={() => {
                    const next = new Set(chosen);
                    for (const p of shown) {
                      if (allOnPage) next.delete(p);
                      else next.add(p);
                    }
                    setChosen(next);
                  }}
                />
                Select this page
              </label>
              {picked.length > 0 && (
                <span className="text-muted">
                  <strong className="tabular-nums text-ink">{picked.length}</strong> selected
                </span>
              )}
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {picked.length > 0 && (
                <button type="button" className="btn-ghost" onClick={() => setChosen(new Set())}>
                  Deselect
                </button>
              )}
              <button type="button" className="btn-ghost" disabled={picked.length === 0} onClick={removePicked}>
                <HeartOff className="size-4" aria-hidden /> Remove selected
              </button>
              {confirmClear ? (
                <>
                  <button
                    type="button"
                    className="btn-ghost border-rose-300 text-rose-600"
                    onClick={() => {
                      favorites.clear();
                      setChosen(new Set());
                      setConfirmClear(false);
                    }}
                  >
                    Remove all {favorites.pids.length}
                  </button>
                  <button type="button" className="btn-ghost" onClick={() => setConfirmClear(false)}>
                    Keep
                  </button>
                </>
              ) : (
                <button type="button" className="btn-ghost" onClick={() => setConfirmClear(true)}>
                  Clear list
                </button>
              )}
              {canCompare ? (
                <Link href={link.compare(picked)} className="btn-primary">
                  <GitCompareArrows className="size-4" aria-hidden /> Compare {picked.length}
                </Link>
              ) : (
                <span className="btn-primary pointer-events-none opacity-50" aria-disabled>
                  <GitCompareArrows className="size-4" aria-hidden /> Compare
                </span>
              )}
            </div>
          </div>
          {!canCompare && (
            <p className="text-sm text-muted">
              {picked.length > MAX_COMPARE
                ? `Compare takes up to ${MAX_COMPARE} FDOs at once; deselect ${picked.length - MAX_COMPARE}.`
                : `Select two to ${MAX_COMPARE} favorites to compare them.`}
            </p>
          )}
          {favorites.pids.length >= MAX_FAVORITES && (
            <Callout tone="amber">
              The list holds at most {MAX_FAVORITES.toLocaleString("en")} favorites. Remove some to add others.
            </Callout>
          )}
          <FdoResults pids={shown} view={view} selection={view === "cards" || view === "table" ? selection : undefined} />
          <Pager
            skip={skip}
            limit={PAGE}
            shown={shown.length}
            total={favorites.pids.length}
            onChange={toPage}
          />
        </div>
      )}
    </>
  );
}
