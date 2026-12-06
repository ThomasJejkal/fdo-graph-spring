"use client";

import { Heart } from "lucide-react";
import clsx from "clsx";
import { useFavorites } from "@/lib/favorites";

/** A heart that adds an FDO to the favorites, or takes it out again. */
export function FavoriteButton({
  pid,
  title,
  withText = false,
  className,
}: {
  pid: string;
  title: string;
  withText?: boolean;
  className?: string;
}) {
  const favorites = useFavorites();
  const on = favorites.has(pid);
  const blocked = !on && favorites.full;
  const text = on ? "Remove from favorites" : blocked ? "The favorites are full" : "Add to favorites";
  return (
    <button
      type="button"
      aria-pressed={on}
      aria-label={`${text}: ${title}`}
      title={text}
      disabled={blocked}
      onClick={() => favorites.toggle(pid)}
      className={clsx(
        "inline-flex shrink-0 items-center gap-1.5 rounded-md p-1 text-sm transition disabled:cursor-not-allowed disabled:opacity-40",
        on ? "text-rose-500" : "text-muted hover:text-rose-500",
        withText && "border border-line bg-panel px-2.5 py-1.5 font-medium hover:bg-soft",
        className,
      )}
    >
      <Heart className={clsx("size-4", on && "fill-current")} aria-hidden />
      {withText && (on ? "Favorite" : "Add to favorites")}
    </button>
  );
}
