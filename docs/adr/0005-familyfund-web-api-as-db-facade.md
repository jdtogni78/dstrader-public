# 0005 — FamilyFund web API as the only DB-shaped surface (no JDBC)

- **Status:** Accepted
- **Date:** 2026-05-29 (back-filled — has been the contract since
  `HTTPUtils` / `TradePortfolio` were introduced)
- **Deciders:** repo owner (`jdtogni78`)
- **Tags:** integrations, database, security, architecture

## Context

DSTrader needs persistent reference data and a way to write back the
day's prices and positions:

- Portfolio definitions when launched with source `API` (asset
  allocations, strategy name, cash-reserve target).
- Daily writebacks of asset prices and per-account positions.
- A "missing-price gaps" probe used by `AssetReportRun`.
- Exchange-holiday tables (see [ADR-0002](0002-three-tier-exchange-holiday-fallback.md)).

All of those facts live in the FamilyFund Laravel app's MariaDB store.
[FamilyFund](https://github.com/jdtogni78/FamilyFund) is the sibling
service maintained by the same operator. Two natural options:

1. **Connect DSTrader directly to MariaDB over JDBC.** Lowest latency,
   broadest read flexibility — but pulls a DB driver into DSTrader's
   classpath, distributes a DB user/password to DSTrader's secret bundle,
   and couples DSTrader's compile target to FamilyFund's schema.
2. **Go through FamilyFund's HTTP API.** Higher per-call cost; couples
   DSTrader only to the API contract (which is what the FamilyFund team
   already owns); credentials become a Bearer token instead of a DB user.

## Decision

**DSTrader never reaches MariaDB directly. Every persistence path goes
through FamilyFund's HTTP API.**

- `pom.xml` carries **no JDBC driver** (no MariaDB, MySQL, Postgres,
  H2, etc.); see [`pom.xml`](../../pom.xml) — `httpclient` is on the
  classpath, JDBC is not.
- Auth: Bearer token (Laravel Sanctum). `FF_API_TOKEN` env var wins,
  with `familyfund.api_token` in `familyfund.properties` as a fallback
  ([`HTTPUtils.java:39-52`](../../src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java),
  [`HolidayAPIClient.java:47-59`](../../src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java)).
- Endpoints (full list:
  [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §2):
  - `GET  /api/trade_portfolios[/{account}]` — portfolio config (FF→DST).
  - `POST /api/asset_prices_bulk_update` — price writeback (DST→FF).
  - `POST /api/portfolio_assets_bulk_update` — position writeback (DST→FF).
  - `GET  /api/asset_prices/gaps?days=&exchange=` — gaps probe (FF→DST).
  - `GET  /api/exchange_holidays/{exchange}/{year}` — holiday table
    (FF→DST; see [ADR-0002](0002-three-tier-exchange-holiday-fallback.md)).
- **Anti-corruption layer.** The wire types
  `TradePortfolio` / `TradePortfolio.Item`
  ([`TradePortfolio.java:14-42`](../../src/main/java/com/dotstar/dstrader/portfolio/setup_api/TradePortfolio.java))
  mirror the FF JSON 1:1 (raw `int` IDs, snake_case fields). They're
  converted to the domain `Portfolio` model in **one place**:
  `Portfolio.createPortfolioFromAPI(tradePortfolioAPI)`. No other code is
  allowed to reference `tradePortfolio.cash_reserve_target` etc.
- **Asymmetric error handling — accepted residual risk.**
  `HTTPUtils.sendPost` throws on non-2xx (so a silent FF miss surfaces
  as a failed daily run,
  [`HTTPUtils.java:78-81`](../../src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java)).
  `sendGet` / `sendGetJson` deserialize unconditionally — a 401 / 5xx
  surfaces only as a downstream JSON parse failure or empty-object
  behavior. Documented in
  [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §2 "Error handling".

## Consequences

- **Schema decoupling.** A FamilyFund schema change can't break the
  DSTrader build — only an API-contract change can. Across the
  go-public split (sanitization, mirror to `dstrader-public`) we ship
  the API client, not the schema.
- **No DB credentials in this repo's secret bundle.** Only the FF
  Sanctum bearer token, plus the SMTP creds (ADR-0004). Materially
  simplifies what `dstrader-secrets` and the SOPS+age envelope have to
  hold; see [`docs/SECURITY.md`](../SECURITY.md) "Secret surface".
- **HTTP costs paid per call.** FF is the only DB-shaped surface, so
  the daily-run hits it 3–5 times per portfolio. Acceptable at our
  scale; FF runs on `localhost:3000` in prod (loopback inside the
  container stack, see [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md) §5).
- **`portfolio.utils.HolidayAPIClient` is allowed an exception** — it
  derives its base URL from `familyfund.price_url` rather than going
  through `HTTPUtils`. That historical split is documented in
  [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §4 and remains acceptable
  because the auth + endpoint scheme are identical.
- **Asymmetric write/read error handling is a known drift point.** If a
  future read endpoint matters for correctness (e.g. gaps backfill), the
  caller has to add its own status guard — `HTTPUtils.sendGet` won't.
  Restoring symmetry is in scope the next time `sendGet` is touched.

## Alternatives considered

- **Direct JDBC.** Lower latency and unlocks ad-hoc SQL — at the cost
  of a DB user in the secret bundle, the JDBC driver on the classpath,
  and schema coupling. Wins are not worth the price for a once-per-
  runtime batch job.
- **gRPC / a typed RPC layer.** Would buy compile-time schema checks
  but FamilyFund is already a Laravel/Sanctum app with a stable JSON
  shape — adding gRPC means a generator + a code-gen step on both sides
  for the same wire facts. Plain JSON + the anti-corruption layer pays
  for itself today.
- **A read-replica DB.** Would address the latency objection but not
  the secret-bundle or schema-coupling ones, and prod is single-host
  anyway.

## References

- [`docs/INTEGRATIONS.md`](../INTEGRATIONS.md) §2 — endpoints + error
  handling.
- [`docs/DATABASE.md`](../DATABASE.md) §1 (confirms "no direct DB
  driver") and §2 (endpoint → table map).
- [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md) §1, §2 — C4 view that
  shows FF + MariaDB as a single external boundary.
- [`docs/SECURITY.md`](../SECURITY.md) — what the API token + the
  no-DB-driver choice mean for the secret surface.
