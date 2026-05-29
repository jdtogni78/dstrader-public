# AGENTS.md — DSTrader memory bank

This is the agent-readable index of stable, curated docs for this repo. It
follows the 2025/2026 `AGENTS.md` convention: one file at the repo root,
linking into topical files under `docs/`. Humans and AI agents read the
same map.

> **Stub:** the memory-bank initiative is rolling out one subsystem ticket
> at a time. Entries below cover what's been written so far; the index will
> grow as more tickets land. The full umbrella is tracked on the
> [Trading & Fund](https://github.com/users/jdtogni78/projects/1) board.

## Quick orientation

DSTrader is a portfolio trading automation system that connects to
Interactive Brokers (IB), runs a strategy per portfolio, and places orders.
Start with [CLAUDE.md](CLAUDE.md) for the high-level architecture map and
the build/test/run commands.

- Language/build: Java 17 + Maven (`mvn clean package`)
- Entry point: `com.dotstar.dstrader.DailyRun`
- Live counterparty: Interactive Brokers TWS
- Companion repos: [FamilyFund](../FamilyFund) (web app + holiday source),
  `dstrader-aws` (deployment), `dstrader_python` (research),
  `DSTraderAnalysis` (analytics).

## Subsystems

| Doc | Covers |
|---|---|
| [docs/SUBSYSTEM_TRADING_ENGINE.md](docs/SUBSYSTEM_TRADING_ENGINE.md) | `DailyRun` entry point, IB connection, daily run loop, `RunState` state machine, strategy + executor selection, persistence layout |
| [docs/SUBSYSTEM_HOLIDAY_SYNC.md](docs/SUBSYSTEM_HOLIDAY_SYNC.md) | Three-tier holiday loader, FamilyFund REST source, `RefreshHolidays` CLI, failure modes, one-cycle sequence |

## Setup / operations

| Doc | Covers |
|---|---|
| [docs/SETUP.md](docs/SETUP.md) | From-zero Mac install: Java/Maven, TWS, `twsapi` jar |
| [docs/SECRETS.md](docs/SECRETS.md) | `mail.properties`, `FF_API_TOKEN`, where each is read |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Branch/commit conventions for outside contributors |
| [SECURITY.md](SECURITY.md) | Vulnerability reporting |

## Implementation notes (older, scoped docs at repo root)

These predate the memory-bank pattern and are linked here for completeness.
The subsystem docs above are the canonical entry point; these are deeper
dives that get referenced by name where relevant.

- [HOLIDAY_MANAGEMENT_IMPLEMENTATION.md](HOLIDAY_MANAGEMENT_IMPLEMENTATION.md)
  — full design of the holiday-sync rollout (FamilyFund side included).
- [TEST_COVERAGE_HOLIDAY_SYNC.md](TEST_COVERAGE_HOLIDAY_SYNC.md) — test
  matrix for the holiday subsystem.
- [EXCHANGE_HOLIDAY_DATA_SOURCES.md](EXCHANGE_HOLIDAY_DATA_SOURCES.md) —
  survey of external holiday data providers.
- [TRADING_CALENDAR_SETUP.md](TRADING_CALENDAR_SETUP.md) — operating the
  upstream `apptastic-software/trading-calendar` service.
- [MANUAL_INTEGRATION_TEST.md](MANUAL_INTEGRATION_TEST.md) — IB paper/live
  manual smoke-test procedure.
- [Investments.md](Investments.md) — portfolio configuration reference.
- [COVERAGE_PLAN.md](COVERAGE_PLAN.md) — test-coverage roadmap.

## Project tracking

Work for this repo is tracked on the **Trading & Fund** GitHub Project
(user-level project #1): <https://github.com/users/jdtogni78/projects/1>.
See [CLAUDE.md](CLAUDE.md) for the `gh project` commands.
