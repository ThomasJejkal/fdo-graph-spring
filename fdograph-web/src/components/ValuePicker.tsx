"use client";

import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { api } from "@/lib/api";
import { formatFull, shorten } from "@/lib/format";
import { useDebounced } from "@/lib/useDebounced";
import { Combobox } from "./Combobox";

/**
 * Picks one of the values an info type takes, the most used first. The list is narrowed by the text, and the text
 * itself can be taken as a value to match by "contains" instead of exactly.
 */
export function ValuePicker({
  infoType,
  onPick,
  placeholder = "Pick a value",
}: {
  infoType: string;
  onPick: (value: string, exact: boolean) => void;
  placeholder?: string;
}) {
  const [text, setText] = useState("");
  const q = useDebounced(text);
  const { data, isFetching } = useQuery({
    queryKey: ["value-options", infoType, q],
    queryFn: ({ signal }) => api.values(infoType, q, 0, 30, signal),
    placeholderData: (previous) => previous,
  });
  const options = (data ?? []).map((v) => ({
    id: `v:${v.value}`,
    title: shorten(v.name ?? v.value, 80),
    detail: v.name ? shorten(v.value, 80) : undefined,
    right: `${formatFull(v.occurrences)} FDOs`,
  }));
  const free = text.trim();
  if (free && !(data ?? []).some((v) => v.value === free)) {
    options.push({ id: `c:${free}`, title: `Contains “${free}”`, detail: "Matches parts of a value, ignoring case", right: "" });
  }
  return (
    <Combobox
      label="Value"
      value={text}
      onValueChange={setText}
      loading={isFetching}
      placeholder={placeholder}
      empty="This info type has no values"
      options={options}
      onSelect={(option) => {
        // the option itself carries the value to commit, so it cannot drift from what was clicked
        const contains = option.id.startsWith("c:");
        onPick(option.id.slice(2), !contains);
        setText("");
      }}
    />
  );
}
