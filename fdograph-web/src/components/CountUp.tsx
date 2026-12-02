"use client";

import { useEffect, useRef, useState } from "react";
import { formatCompact, formatFull } from "@/lib/format";

/** Counts up to the number once, unless the user prefers reduced motion; the full number is the accessible text. */
export function CountUp({ value, compact = true }: { value: number; compact?: boolean }) {
  const [shown, setShown] = useState(value);
  const done = useRef(false);

  useEffect(() => {
    if (done.current || window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      setShown(value);
      return;
    }
    done.current = true;
    const start = performance.now();
    const duration = 900;
    let frame = 0;
    const tick = (now: number) => {
      const t = Math.min(1, (now - start) / duration);
      setShown(Math.round(value * (1 - Math.pow(1 - t, 3))));
      if (t < 1) frame = requestAnimationFrame(tick);
    };
    setShown(0);
    frame = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frame);
  }, [value]);

  return (
    <span title={formatFull(value)} aria-label={formatFull(value)}>
      <span aria-hidden>{compact ? formatCompact(shown) : formatFull(shown)}</span>
    </span>
  );
}
