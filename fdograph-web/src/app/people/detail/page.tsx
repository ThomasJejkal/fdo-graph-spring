import type { Metadata } from "next";
import { Suspense } from "react";
import { EntityDetailPage } from "@/components/EntityDetailPage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "Person or organization" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <EntityDetailPage />
    </Suspense>
  );
}
