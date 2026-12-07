import type { NextRequest } from "next/server";
import { NextResponse } from "next/server";

/**
 * The browser only talks to this app: /api/graph/* is forwarded to the Spring service. That avoids CORS, keeps the
 * service URL out of the bundle, and is the one place to add a token (Keycloak) and access logging later. It is a
 * route handler rather than a rewrite so FDOGRAPH_API_URL is read at runtime and the response can be streamed.
 */
const apiUrl = () => (process.env.FDOGRAPH_API_URL ?? "http://localhost:8080").replace(/\/$/, "");

const PREFIX = "/api/graph/";

export async function GET(request: NextRequest) {
  const { pathname } = request.nextUrl;
  const path = pathname.startsWith(PREFIX) ? pathname.slice(PREFIX.length) : pathname.slice("/api/graph".length);
  const url = `${apiUrl()}/${path}${request.nextUrl.search}`;
  const upstream = await fetch(url, { headers: request.headers, method: "GET" });
  return new NextResponse(upstream.body, {
    status: upstream.status,
    statusText: upstream.statusText,
    headers: contentType(upstream),
  });
}

export async function POST(request: NextRequest) {
  const { pathname } = request.nextUrl;
  const path = pathname.startsWith(PREFIX) ? pathname.slice(PREFIX.length) : pathname.slice("/api/graph".length);
  const url = `${apiUrl()}/${path}${request.nextUrl.search}`;
  const upstream = await fetch(url, {
    headers: { "content-type": request.headers.get("content-type") ?? "application/json" },
    method: "POST",
    body: await request.arrayBuffer(),
  });
  return new NextResponse(upstream.body, {
    status: upstream.status,
    statusText: upstream.statusText,
    headers: contentType(upstream),
  });
}

function contentType(response: Response): Headers {
  const headers = new Headers();
  const value = response.headers.get("content-type");
  if (value) headers.set("content-type", value);
  return headers;
}
