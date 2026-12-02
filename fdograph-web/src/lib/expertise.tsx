"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";

/**
 * How much the UI tells and shows. It changes the default way results are shown and how things are worded, never
 * what can be done, so a researcher can always switch.
 */
export type Expertise = "guided" | "standard" | "expert";
export type ViewMode = "cards" | "table" | "graph" | "raw";

export const EXPERTISE: Record<Expertise, { title: string; hint: string; defaultView: ViewMode }> = {
  guided: {
    title: "Guided",
    hint: "Plain words, cards and explanations along the way",
    defaultView: "cards",
  },
  standard: {
    title: "Standard",
    hint: "Compact tables and the terms of the field",
    defaultView: "table",
  },
  expert: {
    title: "Expert",
    hint: "Identifiers, raw records and every number",
    defaultView: "raw",
  },
};

const KEY = "fdograph.expertise";

interface Context {
  level: Expertise;
  setLevel: (level: Expertise) => void;
  defaultView: ViewMode;
}

const ExpertiseContext = createContext<Context | null>(null);

export function ExpertiseProvider({ children }: { children: ReactNode }) {
  const [level, setState] = useState<Expertise>("standard");

  useEffect(() => {
    const stored = window.localStorage.getItem(KEY);
    if (stored === "guided" || stored === "standard" || stored === "expert") setState(stored);
  }, []);

  const setLevel = useCallback((next: Expertise) => {
    setState(next);
    window.localStorage.setItem(KEY, next);
  }, []);

  const value = useMemo(
    () => ({ level, setLevel, defaultView: EXPERTISE[level].defaultView }),
    [level, setLevel],
  );
  return <ExpertiseContext value={value}>{children}</ExpertiseContext>;
}

export function useExpertise(): Context {
  const context = useContext(ExpertiseContext);
  if (!context) throw new Error("useExpertise needs an ExpertiseProvider");
  return context;
}

/** Picks the wording for the current level; a missing level falls back to the standard text. */
export function useWording() {
  const { level } = useExpertise();
  return <T,>(texts: { standard: T; guided?: T; expert?: T }): T => texts[level] ?? texts.standard;
}
