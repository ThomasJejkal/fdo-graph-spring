// A stand-in for fdograph-api with a small made-up graph, to work on the UI without Neo4j.
// Usage: npm run mock   (listens on :8080, the default of FDOGRAPH_API_URL)
import { createServer } from "node:http";

const PORT = Number(process.env.PORT ?? 8080);
const ORCID = (n) => `https://orcid.org/0000-0001-0000-${String(n).padStart(4, "0")}`;
const ROR = { rwth: "https://ror.org/04xfq0f34", awi: "https://ror.org/032e6b942", hgf: "https://ror.org/0281dp749" };

const T = {
  name: ["21.T11148/name", "name", "How the FDO is called", "info-type", ["schema:name"]],
  license: ["21.T11148/license", "license", "Terms under which the FDO may be reused", "info-type"],
  type: ["21.T11969/resourceType", "resourceType", "What kind of resource the FDO is", "info-type"],
  contact: ["21.T11148/contact", "contact", "Who to ask about the FDO", "info-type"],
  created: ["21.T11148/dateCreated", "dateCreated", "When the FDO was created", "info-type"],
  meta: ["21.T11148/hasMetadata", "hasMetadata", "Link from data to its metadata", "info-type"],
  method: ["21.T11148/method", "investigationMethod", "How the data was measured", "info-type"],
  schemaDate: ["schema:dateCreated", "schema:dateCreated", "Date of creation", "property"],
  schemaLicense: ["schema:license", "schema:license", "A license document", "property"],
  hdoMeta: ["hdo:HDO_00006069", "hdo:hasMetadata", null, "property"],
};

const usage = { name: [60, 58], license: [52, 4], type: [60, 5], contact: [48, 12], created: [60, 60], meta: [20, 20], method: [30, 7] };
const mappings = [
  ["created", "schemaDate"],
  ["license", "schemaLicense"],
  ["meta", "hdoMeta"],
  ["name", "schemaDate"],
];

const types = Object.entries(T).map(([key, [pid, name, description, kind, alt]]) => {
  const [fdoCount, distinctValues] = usage[key] ?? [0, 0];
  const own = mappings.filter(([a, b]) => a === key || b === key).length;
  return { pid, name, description, altNames: alt ?? [], kind, fdoCount, distinctValues, mappings: own, subsumes: 0, subsumedBy: 0, key };
});
const byPid = Object.fromEntries(types.map((t) => [t.pid, t]));
const publicType = ({ key, ...rest }) => rest;

const LICENSES = ["https://creativecommons.org/licenses/by/4.0/", "https://creativecommons.org/licenses/by-nc/4.0/", "https://opensource.org/licenses/MIT"];
const TYPES = ["Dataset", "Dataset", "Dataset", "Study", "Software"];
const METHODS = ["NMR spectroscopy", "elemental analysis", "mass spectrometry"];
const people = [
  [ORCID(1), "Joshua Heck", ROR.rwth],
  [ORCID(2), "Lena Fischer", ROR.rwth],
  [ORCID(3), "Marta Okafor", ROR.awi],
  [ORCID(4), "Tomas Berg", ROR.awi],
];
const orgs = {
  [ROR.rwth]: ["RWTH Aachen University", [], null],
  [ROR.awi]: ["Alfred Wegener Institute", [], ROR.hgf],
  [ROR.hgf]: ["Helmholtz Association of German Research Centres", ["HGF"], null],
};

const fdos = Array.from({ length: 60 }, (_, i) => {
  const pid = `21.T11981/mock-${String(i).padStart(3, "0")}`;
  const person = people[i % people.length];
  const attrs = [
    [T.name, `${METHODS[i % 3]} of sample ${i}`, false],
    [T.type, TYPES[i % TYPES.length], false],
    [T.created, `2023-0${(i % 9) + 1}-1${i % 9}T00:00:00`, false],
    [T.contact, person[0], false],
  ];
  if (i % 8 !== 0) attrs.push([T.license, LICENSES[i % 3], false]);
  if (i % 2 === 0) attrs.push([T.method, METHODS[i % 3], false]);
  if (i % 3 === 0 && i + 1 < 60) attrs.push([T.meta, `21.T11981/mock-${String(i + 1).padStart(3, "0")}`, true]);
  return {
    pid,
    title: `${METHODS[i % 3]} of sample ${i}`,
    person: person[0],
    attributes: attrs.map(([t, value, fdo]) => ({
      infoType: t[0],
      infoTypeName: t[1],
      value,
      valueName: value === person[0] ? person[1] : null,
      fdo,
    })),
  };
});

const entityOf = (id, fdoCount = null, memberCount = null) => {
  const person = people.find((p) => p[0] === id);
  if (person) return { id, kind: "person", name: person[1], altNames: [], description: null, fdoCount, memberCount };
  const org = orgs[id];
  if (!org) return null;
  return { id, kind: "organization", name: org[0], altNames: org[1], description: null, fdoCount, memberCount };
};
const below = (id) => Object.keys(orgs).filter((o) => o === id || orgs[o][2] === id);
const fdosOfEntity = (id) => {
  const carriers = new Set(
    people.filter((p) => below(id).includes(p[2])).map((p) => p[0]).concat(people.some((p) => p[0] === id) ? [id] : []),
  );
  return fdos.filter((f) => carriers.has(f.person));
};

const page = (items, skip, limit) => ({ total: items.length, exact: true, items: items.slice(skip, skip + limit) });
const matchesFilter = (f, filter) =>
  f.attributes.some(
    (a) =>
      (filter.infoType === null || filter.infoType === undefined || a.infoType === filter.infoType) &&
      ((filter.values ?? []).length === 0 ||
        filter.values.some((v) => (filter.exact ? a.value === v : a.value.toLowerCase().includes(v.toLowerCase())))),
  );

const referrersOf = (pid) => fdos.filter((f) => f.attributes.some((a) => a.fdo && a.value === pid)).length;
const publicFdo = ({ person, ...f }) => ({ ...f, referencedBy: referrersOf(f.pid) });

// the values of the few-valued info types over the first 1000 FDOs, like FacetService
const facetsOf = (pids) => {
  const sample = pids.slice(0, 1000).map((pid) => fdos.find((f) => f.pid === pid));
  const byType = new Map();
  for (const f of sample) {
    for (const a of f.attributes) {
      if (a.fdo) continue;
      const t = byType.get(a.infoType) ?? { name: a.infoTypeName, values: new Map() };
      const v = t.values.get(a.value) ?? { value: a.value, name: a.valueName, fdos: new Set() };
      v.fdos.add(f.pid);
      t.values.set(a.value, v);
      byType.set(a.infoType, t);
    }
  }
  const facets = [];
  for (const [infoType, t] of byType) {
    if (t.values.size > 50) continue;
    const values = [...t.values.values()]
      .map((v) => ({ value: v.value, name: v.name, count: v.fdos.size }))
      .sort((a, b) => b.count - a.count || a.value.localeCompare(b.value));
    if (values.length === 1 && values[0].count >= sample.length) continue;
    facets.push({
      infoType, infoTypeName: t.name,
      fdoCount: Math.min(sample.length, values.reduce((n, v) => n + v.count, 0)),
      more: Math.max(0, values.length - 8), values: values.slice(0, 8),
    });
  }
  facets.sort((a, b) => b.fdoCount - a.fdoCount || a.infoType.localeCompare(b.infoType));
  return { sample: sample.length, complete: pids.length <= 1000, facets };
};
const filtered = (filters) => fdos.filter((f) => filters.every((x) => matchesFilter(f, x))).map((f) => f.pid).sort();

// a stand-in for the fulltext index: words of the query in the title, best match (most words) first
const searched = (q, filters) => {
  const pids = filtered(filters);
  if (!q) return pids;
  const words = q.toLowerCase().replace(/[~"^]/g, " ").split(/\s+/).filter(Boolean);
  const score = (f) => words.filter((w) => f.title.toLowerCase().includes(w)).length;
  return pids
    .map((pid) => fdos.find((f) => f.pid === pid))
    .map((f) => [f, score(f)])
    .filter(([, s]) => s > 0)
    .sort((a, b) => b[1] - a[1] || a[0].pid.localeCompare(b[0].pid))
    .map(([f]) => f.pid);
};

const routes = {
  "GET /statistics/overview": () => ({
    fdos: 40213, infoTypes: 83, mappedInfoTypes: 29, typeUses: 603000, mappedTypeUses: 411000, properties: 88,
    attributes: 290000, attributeLinks: 603000, values: 120000, mappings: 214, people: 5310, organizations: 702,
    fdoReferences: 18700, mappingClusters: 28, largestCluster: 23,
    relationships: [["HAS_ATTR", 603000], ["HAS_TYPE", 290000], ["HAS_VALUE", 290000], ["SUBSUMES", 1480], ["AFFILIATED_WITH", 4100], ["HAS_PARENT", 520]].map(([type, count]) => ({ type, count })),
    topInfoTypes: types.filter((t) => t.kind === "info-type" && t.fdoCount).sort((a, b) => b.fdoCount - a.fdoCount).map((t) => ({ pid: t.pid, name: t.name, fdoCount: t.fdoCount * 600, mapped: t.mappings > 0 })),
    topPeople: people.map((p, i) => entityOf(p[0], 900 - i * 120, null)),
    topOrganizations: Object.keys(orgs).map((id, i) => entityOf(id, null, 300 - i * 90)),
    computedAt: new Date(Date.now() - 90_000).toISOString(),
  }),
  "GET /info-types": ({ q, kind, mapped, used, sort = "usage", skip = "0", limit = "25" }) => {
    let items = types.filter((t) => (!kind || t.kind === kind) && (mapped === undefined || (t.mappings > 0) === (mapped === "true")) && (used === undefined || (t.fdoCount > 0) === (used === "true")));
    if (q) items = items.filter((t) => `${t.pid} ${t.name} ${t.description ?? ""} ${t.altNames.join(" ")}`.toLowerCase().includes(q.toLowerCase()));
    const order = { usage: (a, b) => b.fdoCount - a.fdoCount, mappings: (a, b) => b.mappings - a.mappings, name: (a, b) => a.name.localeCompare(b.name) }[sort];
    return page(items.sort(order).map(publicType), +skip, +limit);
  },
  "GET /info-types/detail": ({ pid }) => (byPid[pid] ? publicType(byPid[pid]) : [404, "unknown info type " + pid]),
  "GET /info-types/neighborhood": ({ pid, depth = "1" }) => {
    const t = byPid[pid];
    if (!t) return [404, "unknown info type " + pid];
    const edges = mappings.map(([a, b]) => ({ source: T[a][0], target: T[b][0], predicate: "skos:exactMatch" }));
    const reach = new Set([pid]);
    for (let d = 0; d < +depth; d++) for (const e of edges) { if (reach.has(e.source)) reach.add(e.target); if (reach.has(e.target)) reach.add(e.source); }
    return {
      center: pid, truncated: false,
      nodes: [...reach].map((id) => ({ id, label: byPid[id].name, kind: byPid[id].kind, weight: byPid[id].fdoCount })),
      edges: edges.filter((e) => reach.has(e.source) && reach.has(e.target)),
    };
  },
  "GET /info-types/mappings": ({ term }) =>
    mappings.filter(([a, b]) => T[a][0] === term || T[b][0] === term).map(([a, b]) => ({
      subjectId: T[a][0], subjectLabel: T[a][1], predicateId: "skos:exactMatch", objectId: T[b][0], objectLabel: T[b][1],
      mappingJustification: "semapv:ManualMappingCuration", mappingDate: "2025-03-01", authorId: ORCID(1), authorLabel: "Joshua Heck",
    })),
  "GET /info-types/values": ({ value, q, skip = "0", limit = "25" }) => {
    const counts = new Map();
    for (const f of fdos) for (const a of f.attributes) if (a.infoType === value) counts.set(a.value, { value: a.value, name: a.valueName, occurrences: (counts.get(a.value)?.occurrences ?? 0) + 1 });
    let rows = [...counts.values()];
    if (q) rows = rows.filter((r) => `${r.value} ${r.name ?? ""}`.toLowerCase().includes(q.toLowerCase()));
    return rows.sort((a, b) => b.occurrences - a.occurrences || a.value.localeCompare(b.value)).slice(+skip, +skip + +limit);
  },
  "POST /fdos/filter": ({ q, skip = "0", limit = "25" }, body) => searched(q, body.filters).slice(+skip, +skip + +limit),
  "POST /fdos/filter/count": ({ q }, body) => ({ count: searched(q, body.filters).length, exact: true }),
  "POST /fdos/facets": ({ q }, body) => facetsOf(searched(q, body.filters)),
  "GET /fdos/summary": (_, __, all) => (all.pid ?? []).map((pid) => fdos.find((f) => f.pid === pid)).filter(Boolean).map(publicFdo),
  "GET /fdos/backlinks": ({ value }) => fdos.filter((f) => f.attributes.some((a) => a.value === value)).map((f) => f.pid),
  "GET /fdos/by-info-type": ({ infoType, q, skip = "0", limit = "25" }) => {
    let rows = fdos.flatMap((f) => f.attributes.filter((a) => a.infoType === infoType).map((a) => ({ pid: f.pid, infoType, value: a.value, valueName: a.valueName })));
    if (q) rows = rows.filter((r) => r.value.toLowerCase().includes(q.toLowerCase()));
    return page(rows, +skip, +limit);
  },
  "GET /entities": ({ q, kind, skip = "0", limit = "25" }) => {
    const text = q.toLowerCase();
    const all = [...people.map((p) => entityOf(p[0], fdos.filter((f) => f.person === p[0]).length)), ...Object.keys(orgs).map((id) => entityOf(id))];
    return all.filter((e) => (!kind || e.kind === kind) && (`${e.name} ${e.id}`.toLowerCase().includes(text))).slice(+skip, +skip + +limit);
  },
  "GET /entities/detail": ({ id }) => {
    const e = entityOf(id);
    if (!e) return [404, "unknown entity " + id];
    const own = fdosOfEntity(id);
    const roleCount = own.length;
    const members = people.filter((p) => below(id).includes(p[2]));
    return {
      entity: { ...e, fdoCount: own.length, memberCount: e.kind === "organization" ? members.length : null },
      roles: [{ infoType: T.contact[0], infoTypeName: "contact", fdoCount: roleCount }],
      affiliations: e.kind === "person" ? [entityOf(people.find((p) => p[0] === id)[2])] : [],
      parents: e.kind === "organization" && orgs[id][2] ? [entityOf(orgs[id][2])] : [],
      members: e.kind === "organization" ? members.map((p) => entityOf(p[0], fdos.filter((f) => f.person === p[0]).length)) : [],
      children: e.kind === "organization" ? below(id).filter((o) => o !== id).map((o) => entityOf(o)) : [],
      childCount: e.kind === "organization" ? below(id).length - 1 : 0,
    };
  },
  "GET /entities/fdos": ({ id, infoType, skip = "0", limit = "25" }) =>
    page(fdosOfEntity(id).filter((f) => !infoType || f.attributes.some((a) => a.infoType === infoType && a.value === f.person)).map((f) => f.pid).sort(), +skip, +limit),
};

createServer((req, res) => {
  const url = new URL(req.url, "http://mock");
  const handler = routes[`${req.method} ${url.pathname}`];
  const send = (status, body) => {
    res.writeHead(status, { "Content-Type": status === 200 ? "application/json" : "application/problem+json" });
    res.end(JSON.stringify(status === 200 ? body : { status, detail: body }));
  };
  if (!handler) return send(404, `no mock for ${req.method} ${url.pathname}`);
  let raw = "";
  req.on("data", (chunk) => (raw += chunk));
  req.on("end", () => {
    const params = Object.fromEntries(url.searchParams);
    const all = {};
    for (const [k, v] of url.searchParams) (all[k] ??= []).push(v);
    setTimeout(() => {
      try {
        const result = handler(params, raw ? JSON.parse(raw) : undefined, all);
        if (Array.isArray(result) && result.length === 2 && typeof result[0] === "number") send(result[0], result[1]);
        else send(200, result);
      } catch (e) {
        send(500, String(e));
      }
    }, 120);
  });
}).listen(PORT, () => console.log(`mock fdograph-api on http://localhost:${PORT}`));
