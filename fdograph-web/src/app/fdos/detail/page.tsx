import type { Metadata } from "next";
import { Suspense } from "react";
import { FdoDetailPage } from "@/components/FdoDetailPage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "FDO" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <FdoDetailPage />
    </Suspense>
  );
}
