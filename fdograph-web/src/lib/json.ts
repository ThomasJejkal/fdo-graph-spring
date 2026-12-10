/**
 * Parses a JSON string that holds single-quoted "JSON" (as records of the Python project do), besides the regular
 * double-quoted form. A successful double-quoted read wins; otherwise the single-quoted reading is tried.
 */
export function parseJson(text: string): unknown {
  const trimmed = text.trim();
  // fast path: only try the single-quoted reading when the text is JSON-ish
  if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return undefined;
  for (const candidate of [trimmed, trimmed.replace(/'/g, '"')]) {
    try {
      return JSON.parse(candidate);
    } catch {
      // try the next reading
    }
  }
  return undefined;
}
