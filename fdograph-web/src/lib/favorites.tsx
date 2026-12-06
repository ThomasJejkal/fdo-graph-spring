"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { MAX_FAVORITES, addFavorites, parseFavorites, removeFavorites, type AddResult } from "./favoritesStore";

const KEY = "fdograph.favorites";

interface Context {
  /** The favorites, the latest first. */
  pids: string[];
  /** False until the list is read from the browser; before that, it looks empty. */
  ready: boolean;
  has: (pid: string) => boolean;
  add: (pids: string[]) => AddResult;
  remove: (pids: string[]) => void;
  toggle: (pid: string) => void;
  clear: () => void;
  full: boolean;
}

const FavoritesContext = createContext<Context | null>(null);

/** The favorites are kept in the browser's local storage, and follow changes made in other tabs. */
export function FavoritesProvider({ children }: { children: ReactNode }) {
  const [pids, setPids] = useState<string[]>([]);
  const [ready, setReady] = useState(false);
  const current = useRef<string[]>([]);

  const commit = useCallback((next: string[], write: boolean) => {
    current.current = next;
    setPids(next);
    if (!write) return;
    try {
      window.localStorage.setItem(KEY, JSON.stringify(next));
    } catch {
      // storage is full or blocked: the favorites then last until the page is closed
    }
  }, []);

  useEffect(() => {
    commit(parseFavorites(window.localStorage.getItem(KEY)), false);
    setReady(true);
    const onStorage = (event: StorageEvent) => {
      if (event.key === KEY || event.key === null) commit(parseFavorites(window.localStorage.getItem(KEY)), false);
    };
    window.addEventListener("storage", onStorage);
    return () => window.removeEventListener("storage", onStorage);
  }, [commit]);

  const value = useMemo<Context>(() => {
    const known = new Set(pids);
    return {
      pids,
      ready,
      has: (pid) => known.has(pid),
      add: (more) => {
        const result = addFavorites(current.current, more);
        if (result.added > 0) commit(result.list, true);
        return result;
      },
      remove: (gone) => commit(removeFavorites(current.current, gone), true),
      toggle: (pid) => {
        if (current.current.includes(pid)) commit(removeFavorites(current.current, [pid]), true);
        else commit(addFavorites(current.current, [pid]).list, true);
      },
      clear: () => commit([], true),
      full: pids.length >= MAX_FAVORITES,
    };
  }, [pids, ready, commit]);

  return <FavoritesContext value={value}>{children}</FavoritesContext>;
}

export function useFavorites(): Context {
  const context = useContext(FavoritesContext);
  if (!context) throw new Error("useFavorites needs a FavoritesProvider");
  return context;
}
