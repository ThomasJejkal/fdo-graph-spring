import type { Metadata } from "next";
import { Suspense } from "react";
import { EntityDetailPage } from "@/components/EntityDetailPage";

export const metadata: Metadata = { title: "Person or organization" };

export default function Page() {
  return (
    <Suspense>
      <EntityDetailPage />
    </Suspense>
  );
}
