# 0001 — Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-05-29
- **Deciders:** repo owner (`jdtogni78`)
- **Tags:** process, docs

## Context

DSTrader's significant choices — the IB-only broker path, the holiday-fallback
chain, the FamilyFund-as-DB-facade pattern, the JDK-21 pin — live as prose in
[`docs/ARCHITECTURE.md`](../ARCHITECTURE.md), [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md),
[`docs/SETUP.md`](../SETUP.md), commit messages, and the heads of the
maintainer and the AI agents that work on the repo. None of those is a stable,
discoverable record of **why** a thing is the way it is. The
[memory-bank initiative](../README.md) makes the repo agent-readable; ADRs
are the slice of memory-bank that captures the **decision history** rather
than the current state.

The repo is a single-maintainer project run with assistance from AI agents,
so the audience is (a) future-me, (b) future agents picking it up cold, and
(c) anyone reading the public mirror. All three benefit from short, dated,
status-tagged decision records linked from the index.

## Decision

Adopt Michael Nygard's lightweight ADR template
([nygard-2011](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions))
with one Markdown file per decision and a single index file.

**Convention:**

- Index file: [`docs/DECISIONS.md`](../DECISIONS.md). Lists every ADR with
  `#`, title (link), status, date.
- One ADR per file under [`docs/adr/`](.) named
  `NNNN-kebab-case-slug.md` (zero-padded four digits, monotonic).
- Each ADR has the front-matter block (`Status`, `Date`, `Deciders`, `Tags`)
  then the sections **Context**, **Decision**, **Consequences**, and an
  optional **Alternatives considered** section.
- Status values: `Proposed`, `Accepted`, `Superseded`, `Deprecated` — defined
  in [`docs/DECISIONS.md`](../DECISIONS.md#status-legend).
- Decisions are **immutable once Accepted.** A change in direction gets a new
  ADR; the old one moves to `Superseded` with a `Superseded-By: NNNN` line
  and the new one carries a `Supersedes: MMMM` back-link.
- ADRs are **1–3 pages**, fact-rich, with `path:line` links to the
  load-bearing code where useful — same style as the rest of the
  [memory bank](../README.md).

## Consequences

- A reader (human or agent) opening the repo cold has one place to find
  out *why* a thing is the way it is, in chronological order, separately
  from the current-state docs.
- Every architecturally significant new change has a tiny non-zero cost
  (write the ADR) — acceptable for a maintenance-first repo.
- The seed ADRs (0002–0005) are *back-fills*. They record decisions
  already in force. Going forward, ADRs are written **at decision time**,
  not after the fact; back-filling more existing decisions is fine but
  not blocking.
- A doc-sync checkbox already lives in the PR template
  ([`.github/PULL_REQUEST_TEMPLATE.md`](../../.github/PULL_REQUEST_TEMPLATE.md)) —
  it now also covers "did this PR make an architecturally significant
  decision? if so, add an ADR".

## Alternatives considered

- **Inline rationale in source-code comments.** Loses cross-cutting
  decisions that span multiple files (e.g. "no JDBC anywhere"); rots
  silently when the code moves. Kept for *local* rationale only.
- **A single long `DECISIONS.md` with all decisions inline.** Merge
  conflicts on parallel decision-edits and no per-decision permalink. The
  index-plus-files layout costs nothing extra and reads the same.
- **ADR Tools / MADR with YAML front-matter.** Adds tooling weight for a
  five-person-worth-of-decisions repo. The plain-Markdown Nygard form is
  the minimum that gets the value.

## References

- Nygard, "Documenting Architecture Decisions" (2011) — the template this
  ADR copies.
- [adr.github.io](https://adr.github.io) — community catalogue of variants.
- [`docs/README.md`](../README.md) — memory-bank index that points at this
  practice.
