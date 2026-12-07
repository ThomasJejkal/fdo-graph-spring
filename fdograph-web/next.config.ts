import type { NextConfig } from "next";

/**
 * The browser only talks to this app: /api/graph/* is forwarded to the Spring service (see app/api/graph/[...path]).
 * That avoids CORS and keeps the service URL out of the bundle.
 */
const nextConfig: NextConfig = {
  reactStrictMode: true,
  turbopack: { root: import.meta.dirname },
};

export default nextConfig;
