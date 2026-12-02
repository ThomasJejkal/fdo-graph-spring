"use client";

import { AlertTriangle, Check, Copy, Download, Inbox, Loader2, X } from "lucide-react";
import clsx from "clsx";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { ApiError } from "@/lib/api";
import { copyText } from "@/lib/clipboard";
import { downloadCsv, toCsv } from "@/lib/csv";

/** Copies text and says so: the icon turns into a check mark, or a cross if the browser refused. */
export function CopyButton({
  text,
  label,
  children,
  className = "btn-ghost",
}: {
  text: string | (() => string);
  label: string;
  children?: ReactNode;
  className?: string;
}) {
  const [state, setState] = useState<"idle" | "done" | "failed">("idle");
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  useEffect(() => () => clearTimeout(timer.current), []);
  const Icon = state === "done" ? Check : state === "failed" ? X : Copy;
  return (
    <button
      type="button"
      className={className}
      aria-label={children ? undefined : label}
      title={state === "failed" ? "Copying is blocked by the browser" : label}
      onClick={async () => {
        const ok = await copyText(typeof text === "function" ? text() : text);
        setState(ok ? "done" : "failed");
        clearTimeout(timer.current);
        timer.current = setTimeout(() => setState("idle"), 2000);
      }}
    >
      <Icon className={clsx("size-4", state === "done" && "text-mapped")} aria-hidden />
      {children && <span aria-live="polite">{state === "done" ? "Copied" : state === "failed" ? "Not copied" : children}</span>}
    </button>
  );
}

type Cell = string | number | boolean | null | undefined;

/**
 * Saves a table as CSV. The rows are made when clicked, so a big table costs nothing until it is wanted; they may
 * be fetched, which is why they can be a promise.
 */
export function ExportCsv({
  filename,
  header,
  rows,
  disabled,
  title = "Download this table as a CSV file",
}: {
  filename: string;
  header: string[];
  rows: () => Cell[][] | Promise<Cell[][]>;
  disabled?: boolean;
  title?: string;
}) {
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);
  return (
    <button
      type="button"
      className="btn-ghost px-2.5 py-1.5 text-xs"
      disabled={disabled || busy}
      title={failed ? "The export failed, try again" : title}
      onClick={async () => {
        setBusy(true);
        setFailed(false);
        try {
          downloadCsv(filename, toCsv(header, await rows()));
        } catch {
          setFailed(true);
        } finally {
          setBusy(false);
        }
      }}
    >
      {busy ? <Loader2 className="size-3.5 animate-spin" aria-hidden /> : <Download className="size-3.5" aria-hidden />}
      {failed ? "Failed" : "CSV"}
    </button>
  );
}
export function PageHeader({ title, lead, actions }: { title: string; lead?: ReactNode; actions?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div className="max-w-3xl">
        <h1 className="text-2xl font-semibold tracking-tight">{title}</h1>
        {lead && <p className="mt-1 text-sm text-muted">{lead}</p>}
      </div>
      {actions}
    </div>
  );
}

export function Skeleton({ className }: { className?: string }) {
  return <div aria-hidden className={clsx("animate-pulse rounded-lg bg-line/70", className)} />;
}

export function Spinner({ label = "Loading" }: { label?: string }) {
  return (
    <span role="status" className="inline-flex items-center gap-2 text-sm text-muted">
      <Loader2 className="size-4 animate-spin" aria-hidden />
      {label}…
    </span>
  );
}

export function ErrorBox({ error, retry }: { error: unknown; retry?: () => void }) {
  const unreachable = !(error instanceof ApiError);
  const message = error instanceof Error ? error.message : String(error);
  return (
    <div role="alert" className="card flex items-start gap-3 border-red-200 bg-red-50 p-4 text-sm text-red-900 dark:border-red-900 dark:bg-red-950/50 dark:text-red-100">
      <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />
      <div className="min-w-0">
        <p className="font-medium">{unreachable ? "The graph service could not be reached" : "The query failed"}</p>
        <p className="mt-0.5 break-words text-red-800/90 dark:text-red-200/90">{message}</p>
        {retry && (
          <button type="button" onClick={retry} className="mt-2 font-medium underline underline-offset-2">
            Try again
          </button>
        )}
      </div>
    </div>
  );
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="card flex flex-col items-center gap-2 px-6 py-12 text-center">
      <Inbox className="size-8 text-muted/50" aria-hidden />
      <p className="font-medium">{title}</p>
      {children && <div className="max-w-md text-sm text-muted">{children}</div>}
    </div>
  );
}

export function Badge({ children, tone = "slate" }: { children: ReactNode; tone?: "slate" | "teal" | "amber" | "brand" }) {
  return (
    <span
      className={clsx(
        "inline-flex items-center rounded-md px-1.5 py-0.5 text-xs font-medium",
        tone === "slate" && "bg-soft text-ink",
        tone === "teal" && "bg-teal-50 text-teal-700 dark:bg-teal-900/40 dark:text-teal-200",
        tone === "amber" && "bg-amber-50 text-amber-800 dark:bg-amber-900/40 dark:text-amber-200",
        tone === "brand" && "bg-brand-50 text-brand-700",
      )}
    >
      {children}
    </span>
  );
}

export function Mono({ children, className }: { children: ReactNode; className?: string }) {
  return <code className={clsx("break-all font-mono text-[0.8em] text-muted", className)}>{children}</code>;
}

/** Holds a block of something to read at a glance, e.g., "3 steps", with a short explanation for guided users. */
export function Callout({ children, tone = "brand" }: { children: ReactNode; tone?: "brand" | "amber" }) {
  return (
    <div
      className={clsx(
        "rounded-xl border px-4 py-3 text-sm",
        tone === "brand" ? "border-brand-100 bg-brand-50/60 text-brand-700" : "border-amber-200 bg-amber-50 text-amber-900 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-100",
      )}
    >
      {children}
    </div>
  );
}

export function Pager({
  skip,
  limit,
  shown,
  total,
  exact = true,
  onChange,
}: {
  skip: number;
  limit: number;
  shown: number;
  total?: number;
  exact?: boolean;
  onChange: (skip: number) => void;
}) {
  const hasNext = total !== undefined ? skip + shown < total : shown === limit;
  if (skip === 0 && !hasNext) return null;
  return (
    <div className="flex items-center justify-between pt-3 text-sm text-muted">
      <span>
        {shown === 0 ? 0 : skip + 1}–{skip + shown}
        {total !== undefined && ` of ${total.toLocaleString("en")}${exact ? "" : "+"}`}
      </span>
      <div className="flex gap-2">
        <button type="button" className="btn-ghost" disabled={skip === 0} onClick={() => onChange(Math.max(0, skip - limit))}>
          Previous
        </button>
        <button type="button" className="btn-ghost" disabled={!hasNext} onClick={() => onChange(skip + limit)}>
          Next
        </button>
      </div>
    </div>
  );
}
