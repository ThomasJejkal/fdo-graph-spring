"use client";

import { useEffect } from "react";

export default function GlobalError({ error, reset }: { error: Error & { digest?: string }; reset?: () => void }) {
  useEffect(() => {
    console.error(error);
  }, [error]);

  return (
    <html lang="en">
      <body style={{ margin: 0, background: "var(--color-surface, #0b1220)", color: "var(--color-ink, #e6ebf3)" }}>
        <div
          style={{
            minHeight: "100vh",
            display: "grid",
            placeItems: "center",
            fontFamily: "system-ui, sans-serif",
            padding: "1rem",
          }}
        >
          <div style={{ maxWidth: "26rem", lineHeight: 1.5 }}>
            <p style={{ fontWeight: 600, margin: 0 }}>Something went wrong</p>
            <p style={{ opacity: 0.85, overflowWrap: "anywhere" }}>{error.message}</p>
            {reset && (
              <button
                type="button"
                onClick={() => reset()}
                style={{
                  marginTop: "0.5rem",
                  padding: "0.4rem 0.8rem",
                  borderRadius: 8,
                  border: "1px solid currentColor",
                  background: "transparent",
                  cursor: "pointer",
                }}
              >
                Try again
              </button>
            )}
          </div>
        </div>
      </body>
    </html>
  );
}
