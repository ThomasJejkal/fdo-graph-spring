import type { Metadata } from "next";
import { Suspense } from "react";
import { FavoritesPage } from "@/components/FavoritesPage";

export const metadata: Metadata = { title: "Favorite FDOs" };

export default function Page() {
  return (
    <Suspense>
      <FavoritesPage />
    </Suspense>
  );
}