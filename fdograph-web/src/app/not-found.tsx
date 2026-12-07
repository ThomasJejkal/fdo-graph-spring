import Link from "next/link";
import { Search } from "lucide-react";

export default function NotFound() {
  return (
    <div className="card mx-auto max-w-md p-8 text-center">
      <p className="text-sm font-medium uppercase tracking-wide text-muted">404</p>
      <h1 className="mt-1 text-xl font-semibold">That page could not be found</h1>
      <p className="mt-1 text-sm text-muted">The link may be stale, or the page may have moved.</p>
      <Link href="/" className="btn mt-4 bg-brand-600 text-white hover:bg-brand-700">
        <Search className="size-4" aria-hidden />
        Back to the overview
      </Link>
    </div>
  );
}
