import type { Metadata } from "next";
import { Suspense } from "react";
import { InfoTypesPage } from "@/components/InfoTypesPage";

export const metadata: Metadata = { title: "Info types" };

export default function Page() {
  return (
    <Suspense>
      <InfoTypesPage />
    </Suspense>
  );
}
