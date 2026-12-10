import type { Metadata } from "next";
import { Suspense } from "react";
import { ComparePage } from "@/components/ComparePage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "Compare FDOs" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <ComparePage />
    </Suspense>
  );
}
