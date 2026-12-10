# FDO Graph, Spring Boot edition

A Java 21 / Spring Boot 4 implementation of the [Python `fdo-graph`](../README.md): a Neo4j graph of
FAIR Digital Objects with SSSOM mappings, an ingest CLI, queries and an RDF export. The evaluation
tooling of the Python project is not part of this port.

Licensed under the [Apache License 2.0](LICENSE). The SSSOM files are read by an own small parser
(`SssomReader`) rather than `sssom-java`, which is GPL-3.0.

## Modules

| Module            | What it is                                                                            |
|-------------------|---------------------------------------------------------------------------------------|
| `fdograph-core`   | graph schema, Cypher writer, query and RDF services, model (a library)                |
| `fdograph-ingest` | the ingest CLI: read, gather, enrich, write; also the test fixtures (`testFixtures`)  |
| `fdograph-api`    | the read-only REST service, with content-negotiated RDF export                        |

All Cypher is plain strings over the Neo4j `Driver`; there are no Spring Data repositories or entities.

## Build

The Gradle wrapper is included. A JDK 21 is needed (the toolchain picks it up, or set `JAVA_HOME`).

```
./gradlew build
```

The tests tagged with `@RequiresDocker` start Neo4j through Testcontainers and are **skipped** when no Docker
daemon is reachable. Everything else runs without Docker.

## Configuration

| Environment variable | Default                | Meaning                                                  |
|----------------------|------------------------|----------------------------------------------------------|
| `NEO4J_URI`          | `neo4j://localhost`    | Bolt URI                                                 |
| `NEO4J_USER`         | `neo4j`                |                                                          |
| `NEO4J_PASSWORD`     | `password`             |                                                          |
| `NEO4J_DATABASE`     | `neo4j`                | database to read and write                               |
| `FDOGRAPH_DATA_DIR`  | `../data`              | holds `fdo_pids/*.txt` and `mappings/*.tsv` (ingest only) |

The data directory is the one of the Python project. Fetched responses are cached below it in
`stores-java/`, one SQLite file per source (`fdograph.ingest.stores-dir` overrides this). The Python caches
are pickled and cannot be shared.

## Ingest

```
./gradlew :fdograph-ingest:bootRun --args="clear fdos mappings --scale=1"
```

- Targets: `clear`, `fdos`, `mappings`; without any, `fdos` and `mappings` run.
- `clear` replaces the whole database (destructive!) with `CREATE OR REPLACE DATABASE`, which needs
  **Neo4j Enterprise**. On Community, drop the data by hand and run the other targets.
- `--scale=N` blows the corpus up `N` times along two axes, as in the Python project.
- Network access to `hdl.handle.net`, `pub.orcid.org`, `api.ror.org`, `spdx.org`, `vocabularies.unesco.org`, `pubchem.ncbi.nlm.nih.gov` and `ebi.ac.uk` is needed for
  what the cache lacks or what has expired.

### Cache lifetime (TTL)

A cached entry is used until it is older than the TTL of its source, then fetched again on the next run. The TTL is applied when the cache is read, so changing it affects entries already stored. An enricher sets its own by overriding `ValueEnricher.ttl()`; the default, also used for a missing or non-positive value, is 24 hours.

| Source             | TTL         | Why                                                                     |
|--------------------|-------------|-------------------------------------------------------------------------|
| FDO records        | 7 days | the data itself, but potentially many, so keep it low                   |
| Info types (DTR)   | 7 days      | edited by their owners, rarely change                                   |
| `DtrEntries`       | 7 days      | edited in bursts while a profile is built, otherwise same as Info types |
| `Orcids`           | 14 days     | names rarely change, employments now and then                           |
| `Ror`              | 30 days     | data release every few weeks                                            |
| `OBOOntologyTerms` | 30 days     | OBO releases about monthly                                              |
| `Licenses`         | 30 days     | SPDX releases about quarterly                                           |
| `Compounds`        | 30 days     | PubChem and ChEBI change slowly                                         |
| `UnescoThesaurus`  | 90 days     | revised a few times a year                                              |

### Value enrichers

A value is enriched by the first enricher (sorted by name) that `matches` it; each is a `@Component` implementing
`ValueEnricher`, with its own cache `stores-java/<name>.sqlite` and TTL (see above).

| Enricher           | Values                                                       | Source                                         |
|--------------------|--------------------------------------------------------------|------------------------------------------------|
| `Orcids`           | `https://orcid.org/…`                                        | ORCID API: name, employers (linked to ROR)     |
| `Ror`              | `https://ror.org/…`                                          | ROR API: name, parent organizations            |
| `OBOOntologyTerms` | OBO purls                                                    | EBI OLS4: label, synonyms, definition          |
| `Licenses`         | SPDX (`spdx.org/licenses/…`), Creative Commons and CDLA URLs | SPDX license JSON: name, description           |
| `UnescoThesaurus`  | `http://vocabularies.unesco.org/thesaurus/…` (topics)      | Skosmos REST API: English label, synonyms, scope note |
| `DtrEntries`       | DTR PIDs such as `21.T11148/20dab4d8e6f07348d173`            | handle `?locatt=view:json`: `name`, `description` |
| `Compounds`        | JSON objects of the Compound type `21.T11969/d15381199a44a16dc88d` | PubChem PUG REST and ChEBI API: name, description |

- `Licenses` maps Creative Commons (`creativecommons.org/licenses|publicdomain/…`) and CDLA (`cdla.dev/…`) URLs to
  their SPDX identifier, so `…/licenses/by/4.0/`, `…/by/4.0/deed.en` and `spdx.org/licenses/CC-BY-4.0.json` all get
  the same name. Where SPDX does not list the license (or has no identifier, as for the Public Domain Mark), name
  and description are derived from the URL by regex. Other license URLs are left alone.
- `DtrEntries` matches the pattern `<prefix>.T<n>/<20 hex digits>`; an unregistered PID, or one that resolves to
  something other than a JSON definition, is left bare.
- `UnescoThesaurus` takes the English `prefLabel` as name, the English `altLabel`s as alternative names and the
  `scopeNote` as description. The API only knows the `http` concept URIs, so an `https` value is asked for as `http`.
  Micro-thesauri (`…/thesaurus/mt6.55`) are labelled too.
- `Compounds` reads the molar mass (`21.T11969/6c4d3deac9a49b65886a`, g/mol), the PubChem compound URL (`21.T11969/f9cb9b53273ce0da7739`) and the ChEBI term URL (`21.T11969/2d73f89f4c5b50db60b4`) of a value. The name is the PubChem title, else the ChEBI name, with the molar mass in parentheses, e.g. `Sterone-ring (232.4 g/mol)`; the other name is an alternative name. The description is the one PubChem lists (ChEBI's if it has several), else the ChEBI definition, followed by a link to the compound's page; a compound without description gets a note saying so. A value with only a molar mass has it as name, e.g. `541.33 g/mol`, and a generic description. A compound the services do not know, or an empty PubChem URL, leaves the molar mass as the name, or the value bare. It asks one compound at a time, as PubChem allows five requests per second.
- Info types are not touched by these: they are enriched from the registry in a separate step.

The runnable jar is `fdograph-ingest/build/libs/fdograph-ingest-*.jar`.

## REST API

```
./gradlew :fdograph-api:bootRun
```

A PID contains a slash, so it travels as a query parameter. `limit` defaults to 25, at most 10000.

| Endpoint                                              | Result                                                              |
|-------------------------------------------------------|---------------------------------------------------------------------|
| `GET /search/fdos?q=`                                 | FDOs by summed fulltext score, with their matches                   |
| `GET /search/info-types?q=`                           | info types by fulltext score                                        |
| `POST /fdos/filter?q=`                                | PIDs; body `{"filters":[{"infoType":..,"values":[..],"exact":..}]}`; with `q`, a fulltext search narrowed down by the filters, best match first |
| `POST /fdos/filter/count?q=`                          | `{count, exact}`, capped at 100,000 (10,000 with `q`; `exact: false` then) |
| `POST /fdos/facets?q=`                                | same body as the filter; per info type with ≤ 50 distinct values, its most common values and how many of the first 1,000 found FDOs have them, plus `sample` and `complete` |
| `GET /fdos/summary?pid=&pid=`                         | title and attributes of up to 200 FDOs, in the order of the PIDs, and `referencedBy`, the number of FDOs pointing at each (counted up to 100) |
| `GET /fdos/by-info-type?infoType=&q=`                 | a page of FDO, info type, value rows                                |
| `GET /fdos/backlinks?value=&infoType=`                | PIDs of the FDOs pointing at a value, e.g., another FDO             |
| `GET /fdos/rdf?pid=&pid=`                             | the FDOs as RDF, the first `limit` FDOs if no `pid` given           |
| `GET /info-types?q=&kind=&mapped=&used=&sort=`        | a page of info types with usage and mapping counts                  |
| `GET /info-types/detail?pid=`                         | one info type with its counts                                       |
| `GET /info-types/neighborhood?pid=&depth=`            | the info types reached over mappings, as nodes and edges (depth ≤ 3, ≤ 150 nodes) |
| `GET /info-types/mappings?term=`                      | the mappings an info type takes part in                             |
| `GET /info-types/values?value=&q=`                    | the values of an info type, most used first                         |
| `GET /entities?q=&kind=`                              | people (ORCID) and organizations (ROR) by name or identifier        |
| `GET /entities/detail?id=`                            | an entity with its roles, affiliations, parents, members, children  |
| `GET /entities/fdos?id=&infoType=`                    | a page of PIDs; for an organization, those of everything below it   |
| `GET /statistics/overview`                            | graph-wide numbers, cached (`fdograph.statistics-ttl`, 5 min)       |

`q` of `/search` is a Lucene query, so `indeon~1` searches fuzzily; a query the database rejects is a `400`.
In a filter, a missing `infoType` matches a value of any type, and a predicate such as `schema:dateCreated`
matches every info type it subsumes. A value is matched by `contains`, ignoring case, unless `exact` is set, which
uses the value index and is the fast way to filter by a value picked from `/info-types/values`.
A filter with an `infoType` and no `values` holds for FDOs having any attribute of that type, whatever its value.
With `q` on the filter endpoints, the fulltext index (names, alternative names and descriptions) is asked first for
its best 10,000 FDOs, and the filters are checked for those only.

Lists are ordered by PID, and counts are capped, so no request scans the whole graph.

## Web UI

`fdograph-web` is a Next.js app on top of the REST API, for researchers: a statistics start page, an FDO finder
that picks info types and values from lists, people and organizations, an info type explorer with a mapping graph,
and an interoperability advisor. Results show as cards, table, graph or raw JSON, and the Guided, Standard and
Expert switch in the header sets the default view and the wording. A switch next to it turns on dark mode (it
follows the system setting at first). Graphs are laid out in layers without overlap, nodes can be dragged, and a
click opens an FDO. In the finder, a "Narrow down by" panel lists the values of info types with few values (counted
for the first 1,000 found FDOs) and adds a condition per click, a condition can take an info type with any value,
and cards and table rows mark the FDOs linked to other FDOs, which show a graph in their details. Cards and table rows have a heart that adds an FDO to the favorites, and "Favorite all" adds every FDO a search finds (up to 1,000 favorites). The list is kept in the browser's local storage and shown under "Favorites", where FDOs can be inspected, removed, and, 2 to 10 at a time, compared. The comparison lists what all of them share as rows, one info type each, with the values shown as on the details page. Below, a graph shows the differences: an info type with different values points to a node that lists the values and how many FDOs have each, and info types only some FDOs have hang off the center by a dashed line, naming the FDOs. Every table can be downloaded as CSV, and a search, with its filters, can be shared as a link.

```
cd fdograph-web
npm install
npm run dev          # http://localhost:3000
```

The browser only talks to the Next.js app, which forwards `/api/graph/*` to the API; `FDOGRAPH_API_URL` (default
`http://localhost:8080`) names it. This is also where a Keycloak token and access logging go later (replace the
rewrite in `next.config.ts` by a route handler).

Without Neo4j, `npm run mock` serves a small made-up graph with the same responses on port 8080.
`npm test` runs the unit tests, `npm run build` a production build.

### RDF content negotiation

`/fdos/rdf` answers by `Accept` header (Turtle by default), or by `?format=`, which wins over the header.

| Media type              | `format` |
|-------------------------|----------|
| `text/turtle`           | `ttl`    |
| `application/rdf+xml`   | `rdf`    |
| `application/ld+json`   | `jsonld` |
| `application/n-triples` | `nt`     |
| `application/n-quads`   | `nq`     |
| `application/trig`      | `trig`   |
| `application/rdf+json`  | `rj`     |

Anything else is `406`.

```
curl -H "Accept: application/ld+json" "http://localhost:8080/fdos/rdf?pid=21.T11981/49eba74a-4f36-4a9f-aaa2-ae78a63e8c1a"
```

## Tests

- Docker-free: SSSOM parsing, enrichment, scaling, the SQLite store and HTTP retries (against a local
  server), RDF writers, the controllers over mocked services.
- Docker (`*IT` classes, one shared Neo4j 5.26 container): the graph writer, filter, search, info type and RDF
  services, ported from the Python tests with the same fixtures (`fdograph-ingest/src/testFixtures`, copied from
  `data/test`).