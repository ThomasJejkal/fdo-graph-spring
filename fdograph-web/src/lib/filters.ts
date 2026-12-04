import { z } from "zod";
import type { FilterSpec } from "./api";

/** A condition names an info type, or has values, or both. With a type and no values, any value will do. */
const filterSchema = z.array(
  z
    .object({
      infoType: z.string().nullable(),
      values: z.array(z.string()),
      exact: z.boolean(),
    })
    .refine((f) => f.infoType !== null || f.values.length > 0),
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

/** True for a condition that only asks for the info type to be there. */
export const isTypeOnly = (filter: FilterSpec): boolean => filter.infoType !== null && filter.values.length === 0;

/** Adds a value to the filter of the same info type and exactness; values of one filter are alternatives. */
export function addValue(filters: FilterSpec[], infoType: string | null, value: string, exact: boolean): FilterSpec[] {
  const index = filters.findIndex((f) => f.infoType === infoType && f.exact === exact && !isTypeOnly(f));
  const existing = filters[index];
  if (!existing) return [...filters, { infoType, values: [value], exact }];
  if (existing.values.includes(value)) return filters;
  return filters.map((f, i) => (i === index ? { ...f, values: [...f.values, value] } : f));
}

/** Requires the info type, whatever its value; asking for it twice changes nothing. */
export function addType(filters: FilterSpec[], infoType: string): FilterSpec[] {
  if (filters.some((f) => f.infoType === infoType && isTypeOnly(f))) return filters;
  return [...filters, { infoType, values: [], exact: false }];
}

export const removeFilter = (filters: FilterSpec[], index: number): FilterSpec[] =>
  filters.filter((_, i) => i !== index);

/** Takes a value out of a condition; if it was the last one, the condition goes with it. */
export function removeValue(filters: FilterSpec[], index: number, value: string): FilterSpec[] {
  const target = filters[index];
  if (!target) return filters;
  const values = target.values.filter((v) => v !== value);
  if (values.length === 0) return removeFilter(filters, index);
  return filters.map((f, i) => (i === index ? { ...f, values } : f));
}

/** Whether an exact value of the info type is among the conditions, e.g., because a facet was clicked. */
export const hasExactValue = (filters: FilterSpec[], infoType: string, value: string): boolean =>
  filters.some((f) => f.infoType === infoType && f.exact && f.values.includes(value));

/** Takes an exact value of the info type out of the conditions. */
export function dropExactValue(filters: FilterSpec[], infoType: string, value: string): FilterSpec[] {
  const index = filters.findIndex((f) => f.infoType === infoType && f.exact && f.values.includes(value));
  return index < 0 ? filters : removeValue(filters, index, value);
}
