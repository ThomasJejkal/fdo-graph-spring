import type { FdoAttribute, FdoSummary } from "./schemas";

/** Info types are told apart by the last part of their name or PID, as the PIDs differ between registries. */
const tail = (text: string) => text.replace(/^.*[:#/]/, "").toLowerCase();
const isKnownAs = (a: FdoAttribute, names: string[]) =>
  names.includes(tail(a.infoTypeName ?? "")) || names.includes(tail(a.infoType));

const CONTACT = ["contact", "contactperson", "contactemail"];
const LICENSE = ["license", "licence", "rights"];
const DATE = ["datecreated", "datepublished", "created", "date", "datemodified"];
const KIND = ["digitalobjecttype", "resourcetype", "kernelinformationprofile", "type"];

export interface CardFacts {
  title: string;
  contact?: string;
  license?: string;
  /** Day, month and year, e.g., "10 Jan 2023". */
  date?: string;
  /** What kind of object it is, to color it by. */
  kind?: string;
  attributes: number;
}

const first = (fdo: FdoSummary, names: string[]) => {
  for (const name of names) {
    const found = fdo.attributes.find((a) => isKnownAs(a, [name]) && !a.fdo);
    if (found) return found;
  }
  return undefined;
};

const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

/** "2023-01-10T00:00:00" or "2023-01-10" to "10 Jan 2023"; text that is no date gives undefined. */
export function formatDay(text: string): string | undefined {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(text.trim());
  if (!match) return undefined;
  const [, year, month, day] = match;
  const name = MONTHS[Number(month) - 1];
  if (!name || Number(day) < 1 || Number(day) > 31) return undefined;
  return `${Number(day)} ${name} ${year}`;
}

/** The license as a short name: a known license URL becomes "CC BY 4.0", any other URL its last part. */
export function licenseName(text: string): string {
  if (/creativecommons\.org\/publicdomain\/zero/i.test(text)) return "CC0";
  const creative = /creativecommons\.org\/licenses\/([a-z-]+)\/([\d.]+)/i.exec(text);
  if (creative) return `CC ${creative[1]!.toUpperCase().replace(/-/g, " ")} ${creative[2]}`;
  const spdx = /spdx\.org\/licenses\/([^/\s]+)/i.exec(text) ?? /opensource\.org\/licenses?\/([^/\s]+)/i.exec(text);
  if (spdx) return spdx[1]!.replace(/\.html?$/, "");
  return /^https?:\/\//i.test(text) ? text.replace(/\/+$/, "").replace(/^.*\//, "") || text : text;
}

export function cardFacts(fdo: FdoSummary): CardFacts {
  const contact = first(fdo, CONTACT);
  const license = first(fdo, LICENSE);
  const date = DATE.map((name) => first(fdo, [name])).find((a) => a && formatDay(a.value));
  const kind = first(fdo, KIND);
  return {
    title: fdo.title,
    contact: contact ? (contact.valueName ?? contact.value) : undefined,
    license: license ? licenseName(license.valueName ?? license.value) : undefined,
    date: date ? formatDay(date.value) : undefined,
    kind: kind ? (kind.valueName ?? kind.value) : undefined,
    attributes: fdo.attributes.length,
  };
}

export interface FdoLinks {
  /** FDOs this one points at. */
  references: number;
  /** FDOs pointing at this one, a lower bound if it is at the cap of the API. */
  referencedBy: number;
}

/** The links of an FDO to others, which are what its graph view shows; with none, that view is empty. */
export function fdoLinks(fdo: FdoSummary): FdoLinks {
  return {
    references: new Set(fdo.attributes.filter((a) => a.fdo).map((a) => a.value)).size,
    referencedBy: fdo.referencedBy,
  };
}

export const hasLinks = (links: FdoLinks): boolean => links.references > 0 || links.referencedBy > 0;

/** A stable hue (0-359) for a value, so equal values always get the same color. */
export function hueOf(text: string): number {
  let hash = 2166136261;
  for (let i = 0; i < text.length; i++) {
    hash ^= text.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return (hash >>> 0) % 360;
}

/** A shorter label of a value like "21.T11148/abc" or "https://x.org/Dataset", for a badge. */
export function kindLabel(text: string): string {
  return /^https?:\/\//i.test(text) ? (text.replace(/\/+$/, "").replace(/^.*[/#]/, "") || text) : text;
}
