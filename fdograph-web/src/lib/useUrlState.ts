"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useCallback } from "react";

type Patch = Record<string, string | string[] | null | undefined>;

/**
 * The state of a page lives in its URL, so every result can be bookmarked, shared and reached by the back button.
 * An empty value removes the parameter, which keeps URLs short.
 */
export function useUrlState() {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();

  const update = useCallback(
    (patch: Patch, mode: "replace" | "push" = "replace") => {
      const next = new URLSearchParams(params.toString());
      for (const [key, value] of Object.entries(patch)) {
        next.delete(key);
        for (const one of Array.isArray(value) ? value : [value]) {
          if (one !== undefined && one !== null && one !== "") next.append(key, one);
        }
      }
      const text = next.toString();
      const url = text ? `${pathname}?${text}` : pathname;
      if (mode === "push") router.push(url, { scroll: false });
      else router.replace(url, { scroll: false });
    },
    [params, pathname, router],
  );

  return { params, get: (key: string) => params.get(key) ?? "", getAll: (key: string) => params.getAll(key), update };
}

export function intParam(value: string, fallback: number, min = 0): number {
  const n = Number.parseInt(value, 10);
  return Number.isFinite(n) && n >= min ? n : fallback;
}

export const link = {
  fdo: (pid: string) => `/fdos/detail?pid=${encodeURIComponent(pid)}`,
  compare: (pids: string[]) => `/fdos/compare?${pids.map((p) => `pid=${encodeURIComponent(p)}`).join("&")}`,
  infoType: (pid: string) => `/info-types/detail?pid=${encodeURIComponent(pid)}`,
  entity: (id: string) => `/people/detail?id=${encodeURIComponent(id)}`,
  find: (filters: { infoType: string | null; values: string[]; exact: boolean }[]) =>
    `/fdos?f=${encodeURIComponent(JSON.stringify(filters))}`,
};
