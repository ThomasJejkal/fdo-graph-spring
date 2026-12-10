"use client";

import { useEffect } from "react";

export default function Error({ error, reset }: { error: Error & { digest?: string }; reset?: () => void }) {
  useEffect(() => {
    console.error(error);
  }, [error]);

  return (
    <div className="card mx-auto max-w-md items-start gap-3 border-red-200 bg-red-50 p-4 text-sm text-red-900 dark:border-red-900 dark:bg-red-950/50 dark:text-red-100">
      <div className="min-w-0">
        <p className="font-medium">Something went wrong</p>
        <p className="mt-0.5 break-words text-red-800/90 dark:text-red-200/90">{error.message}</p>
        {reset && (
          <button
            type="button"
            onClick={() => reset()}
            className="mt-2 font-medium underline underline-offset-2 hover:text-ink"
          >
            Try again
          </button>
        )}
      </div>
    </div>
  );
}
