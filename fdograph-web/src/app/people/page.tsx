import type { Metadata } from "next";
import { Suspense } from "react";
import { PeoplePage } from "@/components/PeoplePage";

export const metadata: Metadata = { title: "People & organizations" };

export default function Page() {
  return (
    <Suspense>
      <PeoplePage />
    </Suspense>
  );
}
