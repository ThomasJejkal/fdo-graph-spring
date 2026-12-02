"use client";

import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { formatFull, label } from "@/lib/format";
import { useDebounced } from "@/lib/useDebounced";
import { useState } from "react";
import { Combobox } from "./Combobox";
import { Badge } from "./ui";

/** Picks an info type from the list of all of them, narrowed as the user types. */
export function InfoTypePicker({
  onPick,
  placeholder = "Pick an info type, e.g., “license” or “creator”",
  used,
  autoFocus,
}: {
  onPick: (pid: string, name: string) => void;
  placeholder?: string;
  used?: boolean;
  autoFocus?: boolean;
}) {
  const [text, setText] = useState("");
  const q = useDebounced(text);
  const { data, isFetching } = useQuery({
    queryKey: ["info-type-options", q, used],
    queryFn: ({ signal }) => api.infoTypes({ q, used, sort: "usage", limit: 30 }, signal),
    placeholderData: (previous) => previous,
  });
  return (
    <Combobox
      label="Info type"
      value={text}
      onValueChange={setText}
      loading={isFetching}
      placeholder={placeholder}
      autoFocus={autoFocus}
      empty="No info type matches"
      options={(data?.items ?? []).map((t) => ({
        id: t.pid,
        title: label(t.name, t.pid),
        detail: t.pid,
        right: (
          <span className="flex items-center gap-2">
            {t.mappings > 0 && <Badge tone="teal">mapped</Badge>}
            {t.fdoCount > 0 ? `${formatFull(t.fdoCount)} FDOs` : "unused"}
          </span>
        ),
      }))}
      onSelect={(option) => {
        onPick(option.id, option.title);
        setText("");
      }}
    />
  );
}
