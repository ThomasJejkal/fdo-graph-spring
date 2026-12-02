import type { Metadata } from "next";
import { Suspense } from "react";
import { FdoDetailPage } from "@/components/FdoDetailPage";

export const metadata: Metadata = { title: "FDO" };

export default function Page() {
  return (
    <Suspense>
      <FdoDetailPage />
    </Suspense>
  );
}
