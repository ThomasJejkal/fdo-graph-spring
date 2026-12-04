import { afterEach, describe, expect, it, vi } from "vitest";
import { api, ApiError } from "./api";

function respond(body: unknown, status = 200) {
  const fetchMock = vi.fn().mockResolvedValue(
    new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } }),
  );
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

afterEach(() => vi.unstubAllGlobals());

describe("api", () => {
  it("posts filters as a JSON body and reads the capped count", async () => {
    const fetchMock = respond({ count: 100000, exact: false });
    const filters = [{ infoType: "t", values: ["v"], exact: true }];
    const count = await api.countFdos(filters);

    expect(count).toEqual({ count: 100000, exact: false });
    const [url, init] = fetchMock.mock.calls[0]!;
    expect(url).toBe("/api/graph/fdos/filter/count");
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body)).toEqual({ filters });
  });

  it("asks for facets with the filters and the text, and parses them", async () => {
    const fetchMock = respond({
      sample: 2,
      complete: true,
      facets: [{ infoType: "t", infoTypeName: null, fdoCount: 2, more: 0, values: [{ value: "MIT", name: null, count: 2 }] }],
    });
    const filters = [{ infoType: "t", values: [], exact: false }];
    const result = await api.facets(filters, "spectro");

    expect(result.facets[0]!.values[0]!.count).toBe(2);
    const [url, init] = fetchMock.mock.calls[0]!;
    expect(url).toBe("/api/graph/fdos/facets?q=spectro");
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body)).toEqual({ filters });
  });

  it("repeats a parameter for each PID and encodes them", async () => {
    const fetchMock = respond([]);
    await api.summaries(["21.T/a", "21.T/b"]);
    expect(fetchMock.mock.calls[0]![0]).toBe("/api/graph/fdos/summary?pid=21.T%2Fa&pid=21.T%2Fb");
  });

  it("asks for nothing when there are no PIDs", async () => {
    const fetchMock = respond([]);
    expect(await api.summaries([])).toEqual([]);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("leaves out empty and undefined parameters", async () => {
    const fetchMock = respond({ total: 0, exact: true, items: [] });
    await api.infoTypes({ q: "", kind: undefined, mapped: false, sort: "usage" });
    expect(fetchMock.mock.calls[0]![0]).toBe("/api/graph/info-types?limit=100&mapped=false&sort=usage");
  });

  it("raises an ApiError with the problem detail", async () => {
    respond({ status: 400, detail: "limit must be between 1 and 10000" }, 400);
    const error = await api.overview().catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(400);
    expect((error as ApiError).message).toBe("limit must be between 1 and 10000");
  });

  it("fails loudly when the response does not have the expected shape", async () => {
    respond({ count: "many" });
    await expect(api.countFdos([])).rejects.toThrow();
  });
});
