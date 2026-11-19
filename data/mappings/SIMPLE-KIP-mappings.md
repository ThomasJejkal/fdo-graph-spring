# SIMPLE-KIP mappings

Rationale for `SIMPLE-KIP-mappings.tsv`, which aligns the unregistered attribute types carried
by the fdomoment records — nine `0.SIMPLE/*` names and a bare `version` — with registered DTR
information types.

## Context

`0.SIMPLE` is not a registered naming authority, and `version` is not even handle-shaped:

```
0.SIMPLE/PROFILE   ->  301 "That prefix doesn't live here"
0.NA/0.SIMPLE      ->  100 (no naming authority record)
```

Both are written with the `hdl:` prefix regardless, because that is verbatim the type string the
handle record carries and the term the `InfoType` nodes are keyed on. A dedicated prefix would
expand just as unresolvably while no longer matching those nodes.

They are also rare — across all 37,093 ingested records:

| Info type | Occurrences | Records |
|---|---|---|
| `0.SIMPLE/PROFILE` | 9 | 3 |
| the other eight `0.SIMPLE/*` | 3 each | 3 |
| `version` | 3 | 3 |

`PROFILE` repeats three times per record (`0.SIMPLE/CORE`, `/SOFTWARE`, `/PUBLICATION`). All
three records are the same software at versions 0.1.1, 0.1.2 and 0.1.3, so the entire `0.SIMPLE`
footprint is one project's releases. The KIP types they map onto run 30k–37k.

## Per-row rationale

`broadMatch` where the subject is domain-scoped — the subject is narrower, so the object subsumes
it. `exactMatch` only where the two denote the same property.

| Subject | Object | Why |
|---|---|---|
| `PROFILE` | KernelInformationProfile | Same role: declares the profile the record conforms to. |
| `SOFTWARE_LOCATION` | digitalObjectLocation | A source repository URL is one kind of object location. |
| `README_LOCATION` | landingPageLocation | A README is one kind of human-readable page for the object. |
| `SOFTWARE_LICENSE` | licenseURL | Scoped to software, but the values are the same kind of SPDX license URL. |
| `DOI` | identifier | A DOI is one kind of identifier. Mapped for reach — `identifier` is what the records use. |
| `DOI` | DOI-Identifier-General | Closest DTR type; its schema pattern accepts the bare DOI strings the records hold. |
| `PUBLICATION_TITLE` | name | Mapped for reach — `name` is what the records use. |
| `PUBLICATION_TITLE` | title | Closest DTR type, a plain string title. |
| `PUBLICATION_CREATOR` | contact | A creator is one kind of responsible agent. Mapped for reach. |
| `PUBLICATION_CREATOR` | creator | Same property, incompatible values — see below. |
| `OWNER` | contact | An owner is one kind of responsible agent. |
| `HELMHOLTZ_RESEARCH_FIELD` | topic | A Helmholtz research field is one kind of topic. |
| `version` | version | Same meaning and same value space. |

`DOI-Identifier-General`, `title` and `creator` occur in no ingested record. They are mapped
because they match the meaning more precisely than anything in the corpus does; the row next to
each carries the reach.

## Limitations

`PUBLICATION_CREATOR skos:exactMatch creator` is retained deliberately as an illustration:
`creator` is composite (`creatorName`, `nameIdentifier`) where the records hold a bare ORCID, so
the row is sound at type level and unusable at value level. `contact` and
`KernelInformationProfile` carry milder versions of the same gap.

`0.SIMPLE/SOFTWARE_REPOSITORY_TYPE` is unmapped. Its value is `GitHub`, describing where the code
is hosted rather than what the object is; `genericObjectType` constrains values to an enum of
IANA media types, and DTR searches for `repository`, `codeRepository` and `hosting` returned
nothing applicable.
