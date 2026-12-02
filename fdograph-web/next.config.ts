import type { NextConfig } from "next";

/**
 * The browser only talks to this app: /api/graph/* is forwarded to the Spring service. That avoids CORS, keeps the
 * service URL out of the bundle, and is the one place to put a token (Keycloak) and access logging later, by
 * replacing the rewrite with a route handler.
 */
const apiUrl = (process.env.FDOGRAPH_API_URL ?? "http://localhost:8080").replace(/\/$/, "");

const nextConfig: NextConfig = {
  reactStrictMode: true,
  turbopack: { root: import.meta.dirname },
  async rewrites() {
    return [{ source: "/api/graph/:path*", destination: `${apiUrl}/:path*` }];
  },
};

export default nextConfig;
