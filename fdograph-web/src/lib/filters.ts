import { z } from "zod";
import type { FilterSpec } from "./api";

const filterSchema = z.array(
  z.object({
    infoType: z.string().nullable(),
    values: z.array(z.string()).min(1),
    exact: z.boolean(),
  }),
);

/** Filters live in the URL as JSON, so a search can be shared. A malformed one is dropped instead of breaking the page. */
export function parseFilters(text: string): FilterSpec[] {
  if (!text) return [];
  try {
    const parsed = filterSchema.safeParse(JSON.parse(text));
    return parsed.success ? parsed.data : [];
  } catch {
    return [];
  }
}

export const serializeFilters = (filters: FilterSpec[]): string => (filters.length ? JSON.stringify(filters) : "");

/** Adds a value to the filter of the same info type and exactness; values of one filter are alternatives. */
export function addValue(filters: FilterSpec[], infoType: string | null, value: string, exact: boolean): FilterSpec[] {
  const index = filters.findIndex((f) => f.infoType === infoType && f.exact === exact);
  const existing = filters[index];
  if (!existing) return [...filters, { infoType, values: [value], exact }];
  if (existing.values.includes(value)) return filters;
  return filters.map((f, i) => (i === index ? { ...f, values: [...f.values, value] } : f));
}

export function removeValue(filters: FilterSpec[], index: number, value: string): FilterSpec[] {
  return filters
    .map((f, i) => (i === index ? { ...f, values: f.values.filter((v) => v !== value) } : f))
    .filter((f) => f.values.length > 0);
}
