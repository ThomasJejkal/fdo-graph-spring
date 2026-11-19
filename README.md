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
- Network access to `hdl.handle.net`, `pub.orcid.org` and `ebi.ac.uk` is needed for what the cache lacks.

The runnable jar is `fdograph-ingest/build/libs/fdograph-ingest-*.jar`.

## REST API

```
./gradlew :fdograph-api:bootRun
```

A PID contains a slash, so it travels as a query parameter. `limit` defaults to 25, at most 10000.

| Endpoint                                         | Result                                                     |
|--------------------------------------------------|------------------------------------------------------------|
| `GET /search/fdos?q=`                            | FDOs by summed fulltext score, with their matches          |
| `GET /search/info-types?q=`                      | info types by fulltext score                               |
| `POST /fdos/filter`                              | PIDs; body `{"filters":[{"infoType":..,"values":[..]}]}`   |
| `GET /fdos/backlinks?term=&infoType=`            | PIDs of the FDOs pointing at a term                        |
| `GET /fdos/rdf?pid=&pid=`                        | the FDOs as RDF, the first `limit` FDOs if no `pid` given  |
| `GET /info-types/mappings?term=`                 | the mappings an info type takes part in                    |
| `GET /info-types/values?term=`                   | the values of an info type, most used first                |

`q` is a Lucene query, so `indeon~1` searches fuzzily; a query the database rejects is a `400`.
In a filter, a missing `infoType` matches a value of any type, and a predicate such as `schema:dateCreated`
matches every info type it subsumes.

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