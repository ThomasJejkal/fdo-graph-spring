"use client";

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { ApiError } from "./api";
import { ExpertiseProvider } from "./expertise";
import { FavoritesProvider } from "./favorites";
import { ThemeProvider } from "./theme";

export function Providers({ children }: { children: ReactNode }) {
  const [client] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            staleTime: 60_000,
            refetchOnWindowFocus: false,
            retry: (failures, error) => !(error instanceof ApiError && error.status < 500) && failures < 2,
          },
        },
      }),
  );
  return (
    <QueryClientProvider client={client}>
      <ThemeProvider>
        <ExpertiseProvider>
          <FavoritesProvider>{children}</FavoritesProvider>
        </ExpertiseProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
}
