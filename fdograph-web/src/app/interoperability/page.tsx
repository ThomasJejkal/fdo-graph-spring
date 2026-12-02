import type { Metadata } from "next";
import { InteroperabilityPage } from "@/components/InteroperabilityPage";

export const metadata: Metadata = { title: "Interoperability" };

export default function Page() {
  return <InteroperabilityPage />;
}
