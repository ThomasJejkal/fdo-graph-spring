import type { Metadata } from "next";
import { Suspense } from "react";
import { InfoTypeDetailPage } from "@/components/InfoTypeDetailPage";

export const metadata: Metadata = { title: "Info type" };

export default function Page() {
  return (
    <Suspense>
      <InfoTypeDetailPage />
    </Suspense>
  );
}
