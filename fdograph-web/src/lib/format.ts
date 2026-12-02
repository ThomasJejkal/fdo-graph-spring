const compact = new Intl.NumberFormat("en", { notation: "compact", maximumFractionDigits: 1 });
const full = new Intl.NumberFormat("en");

export const formatCompact = (n: number) => (n < 10_000 ? full.format(n) : compact.format(n));
export const formatFull = (n: number) => full.format(n);

/** A count that may have stopped at a cap, e.g., "100,000+". */
export function formatCount(n: number, exact: boolean): string {
  return exact ? full.format(n) : `${full.format(n)}+`;
}

export function percent(part: number, whole: number): number {
  return whole <= 0 ? 0 : Math.round((part / whole) * 100);
}

export function plural(n: number, one: string, many = `${one}s`): string {
  return n === 1 ? one : many;
}

export function shorten(text: string, max = 80): string {
  return text.length <= max ? text : `${text.slice(0, max - 1)}…`;
}

export function isUrl(text: string): boolean {
  return /^https?:\/\//i.test(text);
}

export function ago(iso: string, now = Date.now()): string {
  const seconds = Math.max(0, Math.round((now - Date.parse(iso)) / 1000));
  if (Number.isNaN(seconds)) return "";
  if (seconds < 45) return "just now";
  if (seconds < 3600) return `${Math.round(seconds / 60)} min ago`;
  if (seconds < 86400) return `${Math.round(seconds / 3600)} h ago`;
  return `${Math.round(seconds / 86400)} d ago`;
}

/** The label of an entity or info type, falling back to the identifier. */
export function label(name: string | null | undefined, id: string): string {
  return name && name.trim() ? name : id;
}

export function orcidShort(id: string): string {
  return id.replace(/^https?:\/\/(orcid|ror)\.org\//, "");
}
