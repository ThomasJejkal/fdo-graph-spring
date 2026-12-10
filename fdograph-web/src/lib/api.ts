import { z } from "zod";
import * as s from "./schemas";

/**
 * The browser only talks to the Next.js app, which forwards /api/graph/* to the Spring service (see next.config.ts).
 * fetch does not get the basePath that next/link adds, so it is added here.
 */
const BASE = `${process.env.NEXT_PUBLIC_BASE_PATH ?? ""}/api/graph`;

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

type Params = Record<string, string | number | boolean | string[] | null | undefined>;

function query(params: Params = {}): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === null || value === "") continue;
    for (const one of Array.isArray(value) ? value : [value]) search.append(key, String(one));
  }
  const text = search.toString();
  return text ? `?${text}` : "";
}

async function request<T extends z.ZodType>(
  schema: T,
  path: string,
  params?: Params,
  init?: RequestInit,
  signal?: AbortSignal,
): Promise<z.infer<T>> {
  const response = await fetch(`${BASE}${path}${query(params)}`, { ...init, signal });
  if (!response.ok) {
    let detail = response.statusText;
    try {
      const problem = await response.json();
      detail = problem.detail ?? problem.message ?? detail;
    } catch {
      /* no JSON body */
    }
    throw new ApiError(response.status, detail || `HTTP ${response.status}`);
  }
  return schema.parse(await response.json());
}

export interface FilterSpec {
  infoType: string | null;
  values: string[];
  exact: boolean;
}

const body = (filters: FilterSpec[]): RequestInit => ({
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ filters }),
});

export type InfoTypeSort = "usage" | "name" | "mappings";

export interface InfoTypeQuery {
  q?: string;
  kind?: "info-type" | "property";
  mapped?: boolean;
  used?: boolean;
  sort?: InfoTypeSort;
  skip?: number;
  limit?: number;
}

export const api = {
  overview: (signal?: AbortSignal) => request(s.overview, "/statistics/overview", {}, undefined, signal),

  infoTypes: (p: InfoTypeQuery = {}, signal?: AbortSignal) =>
    request(s.page(s.infoTypeSummary), "/info-types", { limit: 100, ...p }, undefined, signal),
  infoType: (pid: string, signal?: AbortSignal) =>
    request(s.infoTypeSummary, "/info-types/detail", { pid }, undefined, signal),
  neighborhood: (pid: string, depth: number, signal?: AbortSignal) =>
    request(s.neighborhood, "/info-types/neighborhood", { pid, depth }, undefined, signal),
  mappings: (term: string, signal?: AbortSignal) =>
    request(z.array(s.mappingRow), "/info-types/mappings", { term }, undefined, signal),
  values: (pid: string, q: string, skip = 0, limit = 50, signal?: AbortSignal) =>
    request(z.array(s.valueRow), "/info-types/values", { value: pid, q, skip, limit }, undefined, signal),

  /** With `q`, the FDOs the fulltext index finds for it that satisfy the filters, the best match first. */
  filterFdos: (filters: FilterSpec[], q = "", skip = 0, limit = 25, signal?: AbortSignal) =>
    request(z.array(z.string()), "/fdos/filter", { q, skip, limit }, body(filters), signal),
  countFdos: (filters: FilterSpec[], q = "", signal?: AbortSignal) =>
    request(s.count, "/fdos/filter/count", { q }, body(filters), signal),
  /** The values the FDOs of a result have, for the info types with few values; counted for its first FDOs only. */
  facets: (filters: FilterSpec[], q = "", signal?: AbortSignal) =>
    request(s.facets, "/fdos/facets", { q }, body(filters), signal),
  summaries: (pids: string[], signal?: AbortSignal) =>
    pids.length === 0
      ? Promise.resolve([] as s.FdoSummary[])
      : request(z.array(s.fdoSummary), "/fdos/summary", { pid: pids }, undefined, signal),
  byInfoType: (infoType: string, q: string, skip = 0, limit = 25, signal?: AbortSignal) =>
    request(s.page(s.fdoValue), "/fdos/by-info-type", { infoType, q, skip, limit }, undefined, signal),
  backlinks: (value: string, infoType?: string, skip = 0, limit = 25, signal?: AbortSignal) =>
    request(z.array(z.string()), "/fdos/backlinks", { value, infoType, skip, limit }, undefined, signal),

  entities: (q: string, kind?: "person" | "organization", skip = 0, limit = 20, signal?: AbortSignal) =>
    request(z.array(s.entity), "/entities", { q, kind, skip, limit }, undefined, signal),
  entity: (id: string, signal?: AbortSignal) =>
    request(s.entityDetail, "/entities/detail", { id }, undefined, signal),
  entityFdos: (id: string, infoType: string | undefined, skip = 0, limit = 25, signal?: AbortSignal) =>
    request(s.page(z.string()), "/entities/fdos", { id, infoType, skip, limit }, undefined, signal),

  searchFdos: (q: string, signal?: AbortSignal) =>
    request(z.array(s.fdoHit), "/search/fdos", { q, limit: 10 }, undefined, signal),
  searchInfoTypes: (q: string, signal?: AbortSignal) =>
    request(z.array(s.infoTypeHit), "/search/info-types", { q, limit: 10 }, undefined, signal),
};
