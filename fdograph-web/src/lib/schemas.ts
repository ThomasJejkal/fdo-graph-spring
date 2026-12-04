import { z } from "zod";

/** The response shapes of fdograph-api, mirrored from `Results.java`. Every response is parsed, so a changed API fails loudly. */

const text = z.string().nullable();

export const count = z.object({ count: z.number(), exact: z.boolean() });
export type Count = z.infer<typeof count>;

export const page = <T extends z.ZodType>(item: T) =>
  z.object({ total: z.number(), exact: z.boolean(), items: z.array(item) });

export const fdoValue = z.object({
  pid: z.string(),
  infoType: z.string(),
  value: z.string(),
  valueName: text,
});
export type FdoValue = z.infer<typeof fdoValue>;

export const infoTypeSummary = z.object({
  pid: z.string(),
  name: text,
  description: text,
  altNames: z.array(z.string()),
  kind: z.enum(["info-type", "property"]),
  fdoCount: z.number(),
  distinctValues: z.number(),
  mappings: z.number(),
  subsumes: z.number(),
  subsumedBy: z.number(),
});
export type InfoTypeSummary = z.infer<typeof infoTypeSummary>;

export const graphNode = z.object({
  id: z.string(),
  label: z.string(),
  kind: z.string(),
  weight: z.number(),
});
export type GraphNode = z.infer<typeof graphNode>;

export const graphEdge = z.object({
  source: z.string(),
  target: z.string(),
  predicate: text,
});
export type GraphEdge = z.infer<typeof graphEdge>;

export const neighborhood = z.object({
  center: z.string(),
  truncated: z.boolean(),
  nodes: z.array(graphNode),
  edges: z.array(graphEdge),
});
export type Neighborhood = z.infer<typeof neighborhood>;

export const fdoAttribute = z.object({
  infoType: z.string(),
  infoTypeName: text,
  value: z.string(),
  valueName: text,
  fdo: z.boolean(),
});
export type FdoAttribute = z.infer<typeof fdoAttribute>;

export const fdoSummary = z.object({
  pid: z.string(),
  title: z.string(),
  attributes: z.array(fdoAttribute),
  /** How many FDOs point at this one, counted up to a cap. */
  referencedBy: z.number(),
});
export type FdoSummary = z.infer<typeof fdoSummary>;

export const facetValue = z.object({ value: z.string(), name: text, count: z.number() });
export type FacetValue = z.infer<typeof facetValue>;

export const facet = z.object({
  infoType: z.string(),
  infoTypeName: text,
  fdoCount: z.number(),
  more: z.number(),
  values: z.array(facetValue),
});
export type Facet = z.infer<typeof facet>;

export const facets = z.object({ sample: z.number(), complete: z.boolean(), facets: z.array(facet) });
export type Facets = z.infer<typeof facets>;

export const entity = z.object({
  id: z.string(),
  kind: z.enum(["person", "organization", "other"]),
  name: text,
  altNames: z.array(z.string()),
  description: text,
  fdoCount: z.number().nullable(),
  memberCount: z.number().nullable(),
});
export type Entity = z.infer<typeof entity>;

export const role = z.object({
  infoType: z.string(),
  infoTypeName: text,
  fdoCount: z.number(),
});
export type Role = z.infer<typeof role>;

export const entityDetail = z.object({
  entity,
  roles: z.array(role),
  affiliations: z.array(entity),
  parents: z.array(entity),
  members: z.array(entity),
  children: z.array(entity),
  childCount: z.number(),
});
export type EntityDetail = z.infer<typeof entityDetail>;

export const overview = z.object({
  fdos: z.number(),
  infoTypes: z.number(),
  mappedInfoTypes: z.number(),
  typeUses: z.number(),
  mappedTypeUses: z.number(),
  properties: z.number(),
  attributes: z.number(),
  attributeLinks: z.number(),
  values: z.number(),
  mappings: z.number(),
  people: z.number(),
  organizations: z.number(),
  fdoReferences: z.number(),
  mappingClusters: z.number(),
  largestCluster: z.number(),
  relationships: z.array(z.object({ type: z.string(), count: z.number() })),
  topInfoTypes: z.array(
    z.object({ pid: z.string(), name: z.string(), fdoCount: z.number(), mapped: z.boolean() }),
  ),
  topPeople: z.array(entity),
  topOrganizations: z.array(entity),
  computedAt: z.string(),
});
export type Overview = z.infer<typeof overview>;

export const valueRow = z.object({
  value: z.string(),
  name: text,
  occurrences: z.number(),
});
export type ValueRow = z.infer<typeof valueRow>;

export const mappingRow = z.object({
  subjectId: text,
  subjectLabel: text,
  predicateId: text,
  objectId: text,
  objectLabel: text,
  mappingJustification: text,
  mappingDate: text,
  authorId: text,
  authorLabel: text,
});
export type MappingRow = z.infer<typeof mappingRow>;

export const match = z.object({ value: z.string(), name: text, score: z.number() });
export const fdoHit = z.object({ pid: z.string(), score: z.number(), matches: z.array(match) });
export type FdoHit = z.infer<typeof fdoHit>;

export const infoTypeHit = z.object({ pid: z.string(), name: text, score: z.number() });
export type InfoTypeHit = z.infer<typeof infoTypeHit>;
