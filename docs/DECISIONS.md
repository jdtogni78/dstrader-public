# DSTrader — Architecture Decision Records (index)

The list of significant architectural / design decisions made for DSTrader.
This file is the **index**; each decision lives as a short Markdown file
under [`adr/`](adr/) following Michael Nygard's classic ADR template
([format defined in ADR-0001](adr/0001-record-architecture-decisions.md)).

> "An architecturally significant decision is one that affects the structure,
> non-functional characteristics, dependencies, interfaces, or construction
> techniques." — Michael Nygard

Companion docs: [`ARCHITECTURE.md`](ARCHITECTURE.md) (the **what** — current
structure), [`INTEGRATIONS.md`](INTEGRATIONS.md) (per-external-system
contracts), and the ADRs here (the **why** — choices made along the way).

## Status legend

| Status        | Meaning                                                                |
| ------------- | ---------------------------------------------------------------------- |
| **Proposed**  | Drafted, not yet adopted. Code may or may not reflect it.              |
| **Accepted**  | In force. Code reflects it. New work must conform or supersede.        |
| **Superseded**| Replaced by a later ADR (which links back via `Superseded-By: NNNN`).  |
| **Deprecated**| No longer current but not superseded by a specific replacement.        |

Edit policy: **never** retro-edit an Accepted ADR's body to "fix" a changed
decision — write a new ADR and flip the old one to Superseded with a back-
link. ADRs are immutable history; the index is the moving picture.

## Decisions

| #    | Title                                                                                                       | Status   | Date       |
| ---- | ----------------------------------------------------------------------------------------------------------- | -------- | ---------- |
| 0001 | [Record architecture decisions](adr/0001-record-architecture-decisions.md)                                  | Accepted | 2026-05-29 |
| 0002 | [Three-tier exchange-holiday fallback (API → file → generated NYSE)](adr/0002-three-tier-exchange-holiday-fallback.md) | Accepted | 2026-05-29 |
| 0003 | [Interactive Brokers via local TWS / IB Gateway only](adr/0003-interactive-brokers-via-local-tws.md)        | Accepted | 2026-05-29 |
| 0004 | [Gmail SMTP for the daily report](adr/0004-gmail-smtp-for-daily-report.md)                                  | Accepted | 2026-05-29 |
| 0005 | [FamilyFund web API as the only DB-shaped surface (no JDBC)](adr/0005-familyfund-web-api-as-db-facade.md)   | Accepted | 2026-05-29 |

## Adding an ADR

1. Pick the next number (zero-padded, four digits).
2. Copy an existing file under [`adr/`](adr/) and edit. Keep it
   **1–3 pages**, fact-rich, link to code with `path:line` refs where
   that helps a reader find the load-bearing line.
3. Add a row to the table above with status / date.
4. If the new ADR replaces an older one, set the old one's `Status:` to
   `Superseded` and add a `Superseded-By: NNNN` line. The replacement ADR
   should add a `Supersedes: MMMM` line so cross-links go both ways.
5. Link it from [`../AGENTS.md`](../AGENTS.md) "docs/ index" if it changes
   anything an agent picking up the repo cold should know about.

The seed entries above were back-filled from existing
[`ARCHITECTURE.md`](ARCHITECTURE.md), [`INTEGRATIONS.md`](INTEGRATIONS.md),
[`SECURITY.md`](SECURITY.md), and [`HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](HOLIDAY_MANAGEMENT_IMPLEMENTATION.md)
— they record decisions that were already in force when the ADR practice
itself was adopted. Going forward, ADRs are written **at the time** of the
decision, not after the fact.
