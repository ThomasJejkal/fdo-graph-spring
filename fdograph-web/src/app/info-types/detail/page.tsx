import type { Metadata } from "next";
import { Suspense } from "react";
import { InfoTypeDetailPage } from "@/components/InfoTypeDetailPage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "Info type" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <InfoTypeDetailPage />
    </Suspense>
  );
}
