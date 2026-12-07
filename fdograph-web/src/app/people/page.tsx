import type { Metadata } from "next";
import { Suspense } from "react";
import { PeoplePage } from "@/components/PeoplePage";
import { Skeleton } from "@/components/ui";

export const metadata: Metadata = { title: "People & organizations" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-40" />}>
      <PeoplePage />
    </Suspense>
  );
}
