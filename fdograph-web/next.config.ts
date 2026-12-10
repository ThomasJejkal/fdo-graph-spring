import type { NextConfig } from "next";

/**
 * The browser only talks to this app: /api/graph/* is forwarded to the Spring service. That avoids CORS, keeps the
 * service URL out of the bundle, and is the one place to put a token (Keycloak) and access logging later, by
 * replacing the rewrite with a route handler.
 */
const apiUrl = (process.env.FDOGRAPH_API_URL ?? "http://localhost:8080").replace(/\/$/, "");

/**
 * The sub-path the app is served under, e.g. "/fdograph" (empty for the root). Next.js inlines it at build time, so
 * changing it means building the app again.
 */
const basePath = normalizeBasePath(process.env.FDOGRAPH_BASE_PATH);

function normalizeBasePath(raw: string | undefined): string {
  const trimmed = (raw ?? "").trim().replace(/^\/+|\/+$/g, "");
  return trimmed ? `/${trimmed}` : "";
}

const nextConfig: NextConfig = {
  reactStrictMode: true,
  output: "standalone",
  ...(basePath ? { basePath } : {}),
  env: { NEXT_PUBLIC_BASE_PATH: basePath },
  turbopack: { root: import.meta.dirname },
  async rewrites() {
    return [{ source: "/api/graph/:path*", destination: `${apiUrl}/:path*` }];
  },
};

export default nextConfig;
