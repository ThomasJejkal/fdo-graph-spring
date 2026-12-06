/** The most FDOs that can be favorites; they live in the browser, and the list is fetched page by page. */
export const MAX_FAVORITES = 1000;

export interface AddResult {
  list: string[];
  /** How many of the given PIDs are new favorites now. */
  added: number;
  /** How many of them were favorites already. */
  already: number;
  /** How many could not be added because the list is full. */
  rejected: number;
}

/** Reads the stored list; anything that is not a list of PIDs is ignored, repeated PIDs are dropped. */
export function parseFavorites(text: string | null): string[] {
  if (!text) return [];
  try {
    const data: unknown = JSON.parse(text);
    if (!Array.isArray(data)) return [];
    const pids = data.filter((p): p is string => typeof p === "string" && p !== "");
    return [...new Set(pids)].slice(0, MAX_FAVORITES);
  } catch {
    return [];
  }
}

/** New favorites go in front, in the order given, so the latest come first. */
export function addFavorites(list: string[], pids: string[], max = MAX_FAVORITES): AddResult {
  const known = new Set(list);
  const fresh = [...new Set(pids)].filter((p) => !known.has(p));
  const already = new Set(pids).size - fresh.length;
  const room = Math.max(0, max - list.length);
  const taken = fresh.slice(0, room);
  return {
    list: [...taken, ...list],
    added: taken.length,
    already,
    rejected: fresh.length - taken.length,
  };
}

export function removeFavorites(list: string[], pids: string[]): string[] {
  const gone = new Set(pids);
  return list.filter((p) => !gone.has(p));
}
