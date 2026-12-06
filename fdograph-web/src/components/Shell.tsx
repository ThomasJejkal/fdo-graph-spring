"use client";

import { Boxes, GitCompareArrows, Heart, Home, Moon, Search, Sun, Users, Waypoints } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import type { ReactNode } from "react";
import clsx from "clsx";
import { EXPERTISE, useExpertise, type Expertise } from "@/lib/expertise";
import { useFavorites } from "@/lib/favorites";
import { useTheme } from "@/lib/theme";

const NAV = [
  { href: "/", label: "Overview", icon: Home },
  { href: "/fdos", label: "Find FDOs", icon: Search },
  { href: "/favorites", label: "Favorites", icon: Heart },
  { href: "/people", label: "People & organizations", icon: Users },
  { href: "/info-types", label: "Info types", icon: Boxes },
  { href: "/interoperability", label: "Interoperability", icon: GitCompareArrows },
];

function ExpertiseSwitch() {
  const { level, setLevel } = useExpertise();
  return (
    <div role="radiogroup" aria-label="Level of detail" className="flex rounded-lg border border-line bg-panel p-0.5">
      {(Object.keys(EXPERTISE) as Expertise[]).map((key) => (
        <button
          key={key}
          type="button"
          role="radio"
          aria-checked={level === key}
          title={EXPERTISE[key].hint}
          onClick={() => setLevel(key)}
          className={clsx(
            "rounded-md px-2.5 py-1 text-xs font-medium transition",
            level === key ? "bg-brand-600 text-white shadow-sm dark:text-surface" : "text-muted hover:text-ink",
          )}
        >
          {EXPERTISE[key].title}
        </button>
      ))}
    </div>
  );
}

function ThemeToggle() {
  const { theme, toggle } = useTheme();
  const dark = theme === "dark";
  return (
    <button
      type="button"
      role="switch"
      aria-checked={dark}
      aria-label="Dark mode"
      title={dark ? "Switch to light mode" : "Switch to dark mode"}
      onClick={toggle}
      className="grid size-8 place-items-center rounded-lg border border-line bg-panel text-muted transition hover:text-ink"
    >
      {dark ? <Sun className="size-4" aria-hidden /> : <Moon className="size-4" aria-hidden />}
    </button>
  );
}

export function Shell({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const favorites = useFavorites();
  return (
    <>
      <header className="sticky top-0 z-30 border-b border-line bg-panel/85 backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center gap-x-6 gap-y-2 px-4 py-2.5">
          <Link href="/" className="flex items-center gap-2 font-semibold tracking-tight">
            <span className="grid size-7 place-items-center rounded-lg bg-brand-600 text-white">
              <Waypoints className="size-4" aria-hidden />
            </span>
            FDO Graph
          </Link>
          <nav aria-label="Main" className="order-3 flex w-full gap-1 overflow-x-auto md:order-none md:w-auto">
            {NAV.map(({ href, label, icon: Icon }) => {
              // comparing is done from the favorites, so it belongs to them
              const active =
                href === "/"
                  ? pathname === "/"
                  : href === "/favorites"
                    ? pathname.startsWith("/favorites") || pathname.startsWith("/fdos/compare")
                    : href === "/fdos"
                      ? pathname.startsWith("/fdos") && !pathname.startsWith("/fdos/compare")
                      : pathname.startsWith(href);
              return (
                <Link
                  key={href}
                  href={href}
                  aria-current={active ? "page" : undefined}
                  className={clsx(
                    "flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3 py-1.5 text-sm font-medium transition",
                    active ? "bg-brand-50 text-brand-700" : "text-muted hover:bg-soft hover:text-ink",
                  )}
                >
                  <Icon className="size-4" aria-hidden />
                  {label}
                  {href === "/favorites" && favorites.pids.length > 0 && (
                    <span className="rounded-full bg-brand-100 px-1.5 text-xs tabular-nums text-brand-700">
                      {favorites.pids.length.toLocaleString("en")}
                    </span>
                  )}
                </Link>
              );
            })}
          </nav>
          <div className="ml-auto flex items-center gap-2">
            <ExpertiseSwitch />
            <ThemeToggle />
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-7xl px-4 py-8">{children}</main>
    </>
  );
}
