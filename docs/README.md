# DSTrader — Memory Bank

This directory is DSTrader's **memory bank**: a curated set of stable, checked-in
docs grounded in the actual code. The root [`../AGENTS.md`](../AGENTS.md) is the
single entry point for agents and humans; this file is the longer-form index of
what lives here, with a one-line summary per doc.

Convention follows the [AGENTS.md](https://agents.md) convention for the root
index, plus arc42/[C4-model](https://c4model.com)-inspired topical files for
ARCHITECTURE / SUBSYSTEM docs, Michael Nygard's ADR template for the planned
`DECISIONS.md`, and DDD ubiquitous-language guidance for the planned
`DOMAIN_GLOSSARY.md`. Web research informs the *shape* of each doc; *facts*
come from this repo.

> This index excludes itself (`docs/README.md`). Everything else under `docs/`
> should be listed below.

## Index

### Setup, build, secrets

| Doc                                                            | One-liner                                                                                  |
| -------------------------------------------------------------- | ------------------------------------------------------------------------------------------ |
| [`SETUP.md`](SETUP.md)                                         | From-zero Mac setup: JDK 21, Maven, TWS API local-install, property files, build/test/run. |
| [`SECRETS.md`](SECRETS.md)                                     | What secrets exist (`mail.properties`, `FF_API_TOKEN`); dev vs SOPS+age-encrypted prod.    |

### Memory-bank topical docs (per sibling tickets)

These files are written by separate sub-tickets of the memory-bank initiative
(see the umbrella draft on board #1 — `gh project view 1 --owner jdtogni78 --web`).
Until each is filled in, this section is the agreed naming convention so links
from `AGENTS.md` and from each topical doc to its neighbors stay stable.

| Planned doc                                                | Scope                                                                       |
| ---------------------------------------------------------- | --------------------------------------------------------------------------- |
| `ARCHITECTURE.md`                                          | C4 Level 1 (context) + Level 2 (containers); arc42 chapters 3/5/8.          |
| `DATABASE.md`                                              | Schema, migrations, ERDs (FamilyFund-side DB the holiday cache rides on).   |
| `OPERATIONS.md`                                            | Daily-cron runbook, on-call, failure modes (per SRE handbook).              |
| `DEVELOPMENT.md`                                           | Local dev loop, code style, testing tiers — per AGENTS.md spec.             |
| `SECURITY.md` (memory-bank, *not* the root `SECURITY.md`)  | STRIDE threat model + OWASP-Top-10 mapping.                                 |
| `DOMAIN_GLOSSARY.md`                                       | Trading terms + DSTrader-specific names (ubiquitous language).              |
| `INTEGRATIONS.md`                                          | IB / FamilyFund / mail / Trading Calendar adapters; anti-corruption layers. |
| `SUBSYSTEM_trading_engine.md` + `SUBSYSTEM_holiday_sync.md`| C4 Level 3 (components) for the two main subsystems.                        |

### Decisions

| Doc                                  | One-liner                                                                                  |
| ------------------------------------ | ------------------------------------------------------------------------------------------ |
| [`DECISIONS.md`](DECISIONS.md)       | ADR index (Nygard template); per-decision files under [`adr/`](adr/).                      |

### Pre-existing topical docs (reorganized from repo root by this ticket)

| Doc                                                              | One-liner                                                                                |
| ---------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| [`COVERAGE_PLAN.md`](COVERAGE_PLAN.md)                           | Class-by-class plan to lift line coverage to 70% — progress tracker (last update 2026-01-19). |
| [`EXCHANGE_HOLIDAY_DATA_SOURCES.md`](EXCHANGE_HOLIDAY_DATA_SOURCES.md) | Survey of exchange-holiday data sources + chosen Apptastic self-hosted approach.        |
| [`HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`](HOLIDAY_MANAGEMENT_IMPLEMENTATION.md) | DB-backed holiday system with three-tier fallback (FamilyFund + DSTrader components). |
| [`TRADING_CALENDAR_SETUP.md`](TRADING_CALENDAR_SETUP.md)         | Stand-up guide for the self-hosted Trading Calendar API in Docker.                       |
| [`MANUAL_INTEGRATION_TEST.md`](MANUAL_INTEGRATION_TEST.md)       | End-to-end manual test of the holiday sync path.                                         |
| [`TEST_COVERAGE_HOLIDAY_SYNC.md`](TEST_COVERAGE_HOLIDAY_SYNC.md) | Test inventory for the holiday-sync subsystem (Java + PHP/Laravel sides).                |
| [`Investments.md`](Investments.md)                               | Long-form Family Fund investment thesis / philosophy (background, not architectural).    |
| [`ISSUES_20260102.md`](ISSUES_20260102.md)                       | Snapshot of issues discovered in the 2026-01-02 daily-run log (dated triage notes).      |

> The dated notes (`ISSUES_20260102.md`) and the coverage tracker
> (`COVERAGE_PLAN.md`) are kept as historical/operational artifacts. Don't
> retro-edit them; capture follow-ups in new ADRs or issues instead.

## How agents should use this

1. Read [`../AGENTS.md`](../AGENTS.md) first — it is the entry point.
2. Use the table above to pick the *one* doc that matches the task (architecture,
   secrets, ops, etc.).
3. If something here disagrees with code, **code wins** — open an issue and fix
   the doc in the same PR.
4. Add new memory-bank docs as `docs/<NAME>.md` and register them in both
   `../AGENTS.md` and this README.
