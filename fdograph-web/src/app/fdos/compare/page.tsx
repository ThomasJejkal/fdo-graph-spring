import type { Metadata } from "next";
import { Suspense } from "react";
import { ComparePage } from "@/components/ComparePage";

export const metadata: Metadata = { title: "Compare FDOs" };

export default function Page() {
  return (
    <Suspense>
      <ComparePage />
    </Suspense>
  );
}
