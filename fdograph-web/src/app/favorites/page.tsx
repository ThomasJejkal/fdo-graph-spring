import type { Metadata } from "next";
import { Suspense } from "react";
import { FavoritesPage } from "@/components/FavoritesPage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "Favorite FDOs" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <FavoritesPage />
    </Suspense>
  );
}