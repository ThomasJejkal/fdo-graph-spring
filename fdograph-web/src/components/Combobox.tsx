"use client";

import { Search } from "lucide-react";
import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import clsx from "clsx";

export interface Option {
  id: string;
  title: string;
  detail?: string;
  right?: ReactNode;
}

/**
 * A search box with a list of suggestions, operated with the keyboard (arrows, enter, escape). The caller owns the
 * suggestions, so it can fetch them from the API as the text changes.
 */
export function Combobox({
  value,
  onValueChange,
  options,
  onSelect,
  placeholder,
  loading,
  empty = "Nothing found",
  label,
  autoFocus,
}: {
  value: string;
  onValueChange: (text: string) => void;
  options: Option[];
  onSelect: (option: Option) => void;
  placeholder?: string;
  loading?: boolean;
  empty?: string;
  label: string;
  autoFocus?: boolean;
}) {
  const id = useId();
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const root = useRef<HTMLDivElement>(null);

  useEffect(() => setActive(0), [options]);
  useEffect(() => {
    const close = (e: MouseEvent) => {
      if (!root.current?.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, []);

  const choose = (option: Option) => {
    onSelect(option);
    setOpen(false);
  };

  return (
    <div ref={root} className="relative">
      <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400" aria-hidden />
      <input
        className="input pl-9"
        role="combobox"
        aria-label={label}
        aria-expanded={open}
        aria-haspopup="listbox"
        aria-controls={`${id}-list`}
        aria-activedescendant={open && options[active] ? `${id}-${active}` : undefined}
        aria-autocomplete="list"
        autoComplete="off"
        autoFocus={autoFocus}
        placeholder={placeholder}
        value={value}
        onChange={(e) => {
          onValueChange(e.target.value);
          setOpen(true);
        }}
        onFocus={() => setOpen(true)}
        onKeyDown={(e) => {
          if (e.key === "ArrowDown") {
            e.preventDefault();
            setOpen(true);
            setActive((a) => Math.min(options.length - 1, a + 1));
          } else if (e.key === "ArrowUp") {
            e.preventDefault();
            setActive((a) => Math.max(0, a - 1));
          } else if (e.key === "Enter" && open && options[active]) {
            e.preventDefault();
            choose(options[active]);
          } else if (e.key === "Escape") {
            setOpen(false);
          }
        }}
      />
      {open && (
        <ul
          id={`${id}-list`}
          role="listbox"
          className="card absolute z-20 mt-1 max-h-80 w-full overflow-auto py-1 shadow-lg"
        >
          {options.length === 0 && (
            <li className="px-3 py-3 text-sm text-muted" role="status">
              {loading ? "Searching…" : empty}
            </li>
          )}
          {options.map((option, i) => (
            <li
              key={option.id}
              id={`${id}-${i}`}
              role="option"
              aria-selected={i === active}
              onMouseEnter={() => setActive(i)}
              onMouseDown={(e) => {
                e.preventDefault();
                choose(option);
              }}
              className={clsx("flex cursor-pointer items-center gap-3 px-3 py-2 text-sm", i === active && "bg-brand-50")}
            >
              <span className="min-w-0 flex-1">
                <span className="block truncate font-medium">{option.title}</span>
                {option.detail && <span className="block truncate text-xs text-muted">{option.detail}</span>}
              </span>
              {option.right && <span className="shrink-0 text-xs tabular-nums text-muted">{option.right}</span>}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
