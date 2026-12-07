import type { Metadata } from "next";
import { Suspense } from "react";
import { InfoTypesPage } from "@/components/InfoTypesPage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "Info types" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <InfoTypesPage />
    </Suspense>
  );
}
