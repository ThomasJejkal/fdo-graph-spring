"use client";

import { Braces, LayoutGrid, Network, Table2 } from "lucide-react";
import clsx from "clsx";
import { useExpertise, type ViewMode } from "@/lib/expertise";
import { useUrlState } from "@/lib/useUrlState";

const VIEWS: { id: ViewMode; label: string; icon: typeof Table2 }[] = [
  { id: "cards", label: "Cards", icon: LayoutGrid },
  { id: "table", label: "Table", icon: Table2 },
  { id: "graph", label: "Graph", icon: Network },
  { id: "raw", label: "Raw", icon: Braces },
];

/** The chosen view is in the URL; without one, the expertise level decides. */
export function useView(allowed: ViewMode[] = ["cards", "table", "graph", "raw"]): [ViewMode, (view: ViewMode) => void] {
  const { defaultView } = useExpertise();
  const url = useUrlState();
  const asked = url.get("view") as ViewMode;
  const view = allowed.includes(asked) ? asked : allowed.includes(defaultView) ? defaultView : allowed[0]!;
  return [view, (next) => url.update({ view: next })];
}

export function ViewSwitch({
  view,
  onChange,
  allowed = ["cards", "table", "graph", "raw"],
}: {
  view: ViewMode;
  onChange: (view: ViewMode) => void;
  allowed?: ViewMode[];
}) {
  return (
    <div role="radiogroup" aria-label="Show results as" className="flex rounded-lg border border-line bg-panel p-0.5">
      {VIEWS.filter((v) => allowed.includes(v.id)).map(({ id, label, icon: Icon }) => (
        <button
          key={id}
          type="button"
          role="radio"
          aria-checked={view === id}
          onClick={() => onChange(id)}
          className={clsx(
            "flex items-center gap-1.5 rounded-md px-2.5 py-1.5 text-xs font-medium transition",
            view === id ? "bg-ink text-surface" : "text-muted hover:text-ink",
          )}
        >
          <Icon className="size-3.5" aria-hidden />
          {label}
        </button>
      ))}
    </div>
  );
}
