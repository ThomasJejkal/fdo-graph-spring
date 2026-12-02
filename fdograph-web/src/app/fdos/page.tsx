import type { Metadata } from "next";
import { Suspense } from "react";
import { FinderPage } from "@/components/FinderPage";

export const metadata: Metadata = { title: "Find FDOs" };

export default function Page() {
  return (
    <Suspense>
      <FinderPage />
    </Suspense>
  );
}
