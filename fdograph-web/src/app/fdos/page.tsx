import type { Metadata } from "next";
import { Suspense } from "react";
import { FinderPage } from "@/components/FinderPage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "Find FDOs" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <FinderPage />
    </Suspense>
  );
}
