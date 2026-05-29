# `docs/` — Memory Bank

Curated, stable docs about this repo. The root [`AGENTS.md`](../AGENTS.md) is
the agent-readable index; this directory holds the topical files it links to.

## Index

| Doc | Purpose |
|---|---|
| [`SETUP.md`](SETUP.md) | From-zero Mac setup: JDK 21, Maven, TWS API local-install, IB account config, build, test, run |
| [`SECRETS.md`](SECRETS.md) | Secret surface (`mail.properties`, `FF_API_TOKEN`), dev vs prod, SOPS+age pointer for production |
| [`INVESTMENT_STRATEGY.md`](INVESTMENT_STRATEGY.md) | Domain background: Family Fund goals, why indexes/leveraged ETFs/rebalancing — the rationale behind the strategies in `portfolio.orders` |
| [`HOLIDAY_MANAGEMENT.md`](HOLIDAY_MANAGEMENT.md) | Three-tier holiday fallback architecture (FamilyFund API → resource file → hardcoded), components on both sides, deployment notes |
| [`TRADING_CALENDAR.md`](TRADING_CALENDAR.md) | Setup guide for the self-hosted Apptastic Trading Calendar API that feeds the holiday sync |
| [`HOLIDAY_DATA_SOURCES.md`](HOLIDAY_DATA_SOURCES.md) | Evaluation of 9 holiday data sources (Finnhub, Trading Calendar, TradingHours.com, …) with the implementation choice |
| [`MANUAL_INTEGRATION_TEST.md`](MANUAL_INTEGRATION_TEST.md) | End-to-end manual test workflow for the holiday sync pipeline (FamilyFund DB → API → DSTrader local cache) |
| [`TEST_COVERAGE_HOLIDAY_SYNC.md`](TEST_COVERAGE_HOLIDAY_SYNC.md) | Unit-test inventory for the holiday sync system on both DSTrader (Java/TestNG) and FamilyFund (PHP/Laravel) |
| [`COVERAGE_PLAN.md`](COVERAGE_PLAN.md) | Living checklist of per-class line-coverage goals (target ≥70%); maintained as tests are added |
| [`ISSUES_2026-01-02.md`](ISSUES_2026-01-02.md) | Issue log triaged from `daily_run_20260102.log` (Thread.stop, auto-login retry, GPG trust, FamilyFund `source` field, …) |

## Conventions

- Files in this directory are stable enough to be referenced from `AGENTS.md`
  and from PR/issue templates. Treat renames as breaking — if you rename, grep
  for inbound links first.
- Page length: 1–3 pages, fact-rich. Defer details to code with `path:line`
  refs.
- No `activeContext.md` / `progress.md` — those drift when checked in. Use the
  GitHub board for in-flight state ([Trading & Fund #1](https://github.com/users/jdtogni78/projects/1)).
