# DSTrader — Database

DSTrader has **no direct database connection**. It is a Java/Maven application that:

1. Talks to **Interactive Brokers (TWS)** over the IB Socket API for market data and order placement.
2. Reads from and writes to the **FamilyFund MariaDB** indirectly, via FamilyFund's Laravel HTTP API (`http://localhost:3000/api/...`).

Confirm by inspection: `pom.xml` declares no JDBC driver, no MariaDB/MySQL connector, no Hibernate / JPA. The repo contains zero uses of `java.sql.*`, `Connection`, `PreparedStatement`, etc. (`grep -ri jdbc src/` — no matches.) The "database" from dstrader's perspective is the FamilyFund REST surface.

This doc is the reference for *which tables dstrader's HTTP traffic touches*, the migration tool that owns them, and where the canonical schema lives. For DDL/ERD/backup detail itself, see FamilyFund's own docs.

---

## 1. Engine

- **MariaDB**, InnoDB tables, mostly `utf8mb4 / utf8mb4_unicode_ci` (a few backup tables in the DDL snapshot use `utf8mb4_uca1400_ai_ci`). Shared with FamilyFund.
- **Version pin:** `mariadb:lts` (Docker official image, "Long-Term Support"), per [`FamilyFund/app1/docker-compose.yml`](../../FamilyFund/app1/docker-compose.yml) service `mariadb`. dstrader does not pin its own DB version — whatever LTS the FamilyFund stack is running on is what dstrader sees through the API. TODO(verify): note the resolved major.minor (e.g. `11.4.x`) once FamilyFund's `DATABASE.md` lands; resolve at runtime with `docker exec ffacl-mariadb-1 mariadb --version`.
- **DBs in use** (per `FamilyFund/CLAUDE.md`):
  - `familyfund_dev` — local dev (compose `mariadb` service, creds `famfun_dev / 1234`).
  - `familyfund_prod` — production on `<PROD_HOST>`, deployed via `dstrader-docker`.
  - `familyfund_test0..test9` — isolated per-slot test DBs leased via `~/.familyfund-pool/testpool.sh`.

dstrader holds none of these credentials — it only knows the FamilyFund HTTP base URL (`familyfund.properties`, `*_url` entries).

> The sibling-repo link `../../FamilyFund/...` is correct when this repo is checked out next to `FamilyFund` in `~/dev/` but resolves *outside* the main checkout when reading from a worktree (`~/dev/dstrader-worktrees/<slug>/`). Treat sibling links as best-effort; the absolute reference is always `/Users/claudio1/dev/FamilyFund`.

---

## 2. How dstrader reaches the DB

Configuration: [`familyfund.properties`](../familyfund.properties) (tracked in this repo as a public template — `familyfund.api_token` is intentionally blank/commented; the real token comes from the `FF_API_TOKEN` env var injected at deploy).

| Property | Endpoint | Direction | Java caller |
|---|---|---|---|
| `familyfund.price_url` | `POST /api/asset_prices_bulk_update` | dstrader → DB | `Portfolio.sendAssetReport("price")` |
| `familyfund.position_url` | `POST /api/portfolio_assets_bulk_update` | dstrader → DB | `Portfolio.sendAssetReport("position")` |
| `familyfund.portfolio_setup_url` | `GET /api/trade_portfolios[/{account_name}]` | DB → dstrader | `portfolio.setup_api.TradePortfolio.list()/get()` |
| `familyfund.gaps_url` | `GET /api/asset_prices/gaps?days=&exchange=` | DB → dstrader | `AssetReportRun.gapsCheck` |
| (derived `<base>/api/...`) `GET /api/exchange_holidays/{ex}/{year}` | DB → dstrader | `HolidayAPIClient.fetchHolidays` |

Auth: requests *include* a Sanctum bearer header **only when a token is configured** ([`HTTPUtils.java:47-52`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java)) — `FF_API_TOKEN` env var wins, falling back to `familyfund.api_token` in the properties file. When neither is set the header is omitted, so anonymous requests will reach FF and fail authorization there.

Error handling differs by direction:
- **Writes** (`sendPost`): non-2xx throws `IOException` so a silent DB miss surfaces as a failed daily run ([`HTTPUtils.java:78-81`](../src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java)).
- **Reads** (`sendGet` / `sendGetJson`): the response body is JSON-deserialized **without** a status-code check. A 401/500 surfaces only as a downstream parse failure or empty-object behavior. TODO(verify): if this matters for the gaps backfill, audit those callsites.

```mermaid
flowchart LR
  IB[Interactive Brokers TWS]
  DS[dstrader<br/>Java, no JDBC]
  FF[FamilyFund<br/>Laravel API :3000]
  DB[(MariaDB<br/>familyfund_*)]

  IB -- prices / positions / orders --> DS
  DS -- POST asset_prices_bulk_update --> FF
  DS -- POST portfolio_assets_bulk_update --> FF
  DS -- GET trade_portfolios --> FF
  DS -- GET asset_prices/gaps --> FF
  DS -- GET exchange_holidays/{ex}/{year} --> FF
  FF <-- Eloquent / migrations --> DB
```

---

## 3. Tables dstrader actually touches

Authoritative schema source: the Laravel migration files in `FamilyFund/app1/family-fund-app/database/migrations/`. The DDL snapshot `FamilyFund/database/familyfund_ddl_YYYYMMDD.sql` is a *generated dump* (re-run `generators/dump_ddl.sh` to refresh) and is best treated as read-only reference, not a source of truth.

The endpoints above touch the following tables (read R / write W):

| Table | dstrader role | Schema source (migration file) |
|---|---|---|
| `assets` | R (lookup by `name` + `type` + `data_source`) | `2022_01_07_130412_create_assets_table.php` |
| `asset_prices` | **W** (bulk via `/asset_prices_bulk_update`); R for gaps | `2022_01_07_130441_create_asset_prices_table.php`; bitemporal repair in `2026_01_30_000005_fix_overlapping_asset_prices.php` |
| `portfolios` | R (FK target of `portfolio_assets`, `trade_portfolios`) | `2022_01_07_130423_create_portfolios_table.php` |
| `portfolio_assets` | **W** (bulk via `/portfolio_assets_bulk_update`, posted nightly) | `2022_01_07_130449_create_portfolio_assets_table.php` |
| `trade_portfolios` | R (portfolio config: `account_name`, `cash_target`, `cash_reserve_target`, `max_single_order`, `minimum_order`, `rebalance_period`, `mode`, `tws_query_id`/`tws_token`) | `2022_07_23_212108_create_trade_portfolios_table.php` + the 2024-01-03/08/11 and 2025-01-17 additions |
| `trade_portfolio_items` | R (per-symbol target weights: `symbol`, `type`, `target_share`, `deviation_trigger`) | `2022_07_23_212109_create_trade_portfolio_items_table.php` |
| `exchange_holidays` | R only (via the API endpoint above). Local fallbacks if the API fails: a working-directory `exchange_holidays.json` if present, else the programmatic NYSE generator in `HolidayDataGenerator` (`HolidayManager.java:100-103`). | `2026_01_17_175500_create_exchange_holidays_tables.php` |

### Scope note: orders, fills, calendars

Issue #25's scope bullet lists "positions, orders, fills, holidays, calendars." In the current code:

- **Positions** are in `portfolio_assets` (above) — dstrader writes them nightly.
- **Holidays** are in `exchange_holidays` (above) — dstrader reads them.
- **Orders and fills** have **no FamilyFund table**. dstrader places orders directly through the IB Socket API ([`IBOrderExecutor.java`](../src/main/java/com/dotstar/dstrader/portfolio/orders/IBOrderExecutor.java)); IB is the system of record for orders and fills. Only the resulting *positions* round-trip back to MariaDB.
- **Calendars** has no dedicated table. Trading-day logic is built from `exchange_holidays` plus the NYSE generator fallback. Read the ticket's "calendars" as "exchange-holiday data + local-fallback layer."

TODO(scope-clarify): if a future audit ledger of executed IB orders gets persisted into FF (e.g. `executed_orders`), extend the table above and the diagram.

`exchange_holiday_sync_log` and `holidays_sync_logs` exist in the DDL but are FF-internal audit tables; dstrader does not touch them.

### Bitemporal pattern (worth knowing)

`asset_prices`, `portfolio_assets`, `trade_portfolios`, `portfolio_balances`, and `fund_portfolio` all use a **`(start_dt, end_dt)`** validity window with `end_dt DEFAULT '9999-12-31'`. **FamilyFund's `BulkStoreTrait`** (`app/Http/Controllers/Traits/BulkStoreTrait.php`, used by `AssetPriceAPIControllerExt::bulkStore` and `PortfolioAssetAPIControllerExt::bulkStore`) closes the previous row and inserts a new one rather than overwriting. dstrader posts plain "current value" JSON — it neither knows nor cares about the temporal close logic. The 2026-01-30 repair migration exists because this invariant was historically violated.

---

## 4. Migrations: tool, location, how to apply

**Tool:** Laravel's built-in migrator (`php artisan migrate`). Each migration is a PHP class extending `Illuminate\Database\Migrations\Migration` (newer ones use `return new class extends Migration`) with `up()` / `down()`.

**Location:** `FamilyFund/app1/family-fund-app/database/migrations/`. The naming convention is loosely `YYYY_MM_DD_HHMMSS_<verb>_<noun>_table.php`; the directory has a few legacy deviations (e.g. files containing `copy`) — treat the convention as descriptive, not enforced.

**Apply** (canonical, from `FamilyFund/CLAUDE.md`):

```bash
# Dev (incremental)
docker exec familyfund php artisan migrate

# Dev fresh + seed (DESTROYS dev data)
docker exec familyfund php artisan migrate:fresh
docker exec familyfund php artisan db:seed

# Apply on top of a prod restore + anonymize + seed perms/QA users in one step
app1/family-fund-app/bin/prod-to-dev.sh

# Production (deploy_ff.sh runs migrations as part of the deploy pipeline)
~/dev/dstrader-docker/local/deploy_ff.sh
```

**Migrations dstrader cares about** (must be applied before a dstrader daily run will work end-to-end):

- The 2022-01-07 "create_*" set (assets, asset_prices, portfolios, portfolio_assets).
- The 2022-07-23 trade_portfolios + trade_portfolio_items set.
- The 2024–2025 trade_portfolios additions: `add_trade_portfolio_fund/dates/mode`, `add_tws_query_trade_portfolios`.
- The 2026-01 exchange_holidays set (required for `RefreshHolidays` / `HolidayAPIClient`).

dstrader itself ships **no migrations**; its `bin/` directory contains only repo-hygiene scripts (`install-git-hooks.sh`).

---

## 5. Backup / restore (cross-link)

> Canonical authority: TODO once `docs/OPERATIONS.md` lands (sibling ticket #26). Until then the current source is the **Database Backup** section of [`FamilyFund/CLAUDE.md`](../../FamilyFund/CLAUDE.md) (and the more detailed runbooks under `FamilyFund/docs/runbooks/`).

Summary so this doc is self-contained for emergencies:

- **DDL dump** — from `FamilyFund/app1/family-fund-app/generators/`:
  ```bash
  ./dump_ddl.sh dev --host=127.0.0.1 --port=3306 --user=famfun_dev -p1234
  # writes database/familyfund_ddl_YYYYMMDD.sql
  ```
- **Data dump** — same dir:
  ```bash
  ./dump_data.sh dev --host=127.0.0.1 --port=3306 --user=famfun_dev -p1234
  # writes database/dev/familyfund_dev_data_YYYYMMDD.sql
  ```
- **Prod → dev refresh + anonymize:**
  ```bash
  mysql -h 127.0.0.1 -u famfun_dev -p1234 familyfund_dev \
    < FamilyFund/database/prod/familyfund_prod_data_*.sql
  FamilyFund/app1/family-fund-app/bin/prod-to-dev.sh
  ```
  The wrapper runs `FamilyFund/database/prod_to_dev.sql` for anonymization, then `migrate --force`, then re-seeds permissions and QA users. Skipping it leaves credit-line tables un-migrated and Spatie perms empty.
- **Off-host backups:** prod dumps + the legacy GPG bundle live on `melnick` at `~/familyfund_db_backups/`; pull with `scp -O` (Synology drops SFTP).

From dstrader's side there is **nothing in MariaDB to back up directly** — dstrader holds no DB state. The repo's stateful runtime artifacts (logs, optional working-directory `exchange_holidays.json`, `AssetReportRun` output files) are covered by `OPERATIONS.md` (or the existing `MANUAL_INTEGRATION_TEST.md` / `EXCHANGE_HOLIDAY_DATA_SOURCES.md` notes until that doc exists).

---

## 6. Drift watch (3-month risk)

- `exchange_holidays` schema is the newest of the dstrader-relevant tables (2026-01). If FF reshapes its JSON response shape, `HolidayAPIClient.parseResponse` will **throw** (it reads required keys `holidays.<date>.name`) rather than degrade silently — break loud, debug fast, but the daily run halts.
- The `tws_query_id` / `tws_token` columns on `trade_portfolios` (added 2025-01-17) are sourced from IB. If IB's TWS-Query feature is reworked, verify FF still surfaces these in `/api/trade_portfolios`.
- The bitemporal `(start_dt, end_dt)` invariant on `asset_prices` is enforced server-side via `BulkStoreTrait`. Any new bulk-write path added on the dstrader side must continue to delegate close-then-insert to FF.
- Doc references to specific files like `FamilyFund/database/familyfund_ddl_20260419.sql` will drift as new dumps are generated. The durable reference is the migrations directory; treat DDL dumps as snapshots only.

---

## 7. References

- Source (this repo):
  - `pom.xml`, `familyfund.properties` (template).
  - `src/main/java/com/dotstar/dstrader/portfolio/utils/HTTPUtils.java` — POST/GET to FF.
  - `src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayAPIClient.java` — holiday GET.
  - `src/main/java/com/dotstar/dstrader/portfolio/utils/HolidayManager.java` — API → file → generator fallback chain.
  - `src/main/java/com/dotstar/dstrader/portfolio/model/Portfolio.java` — `sendAssetReport`, `getAssetReport`.
  - `src/main/java/com/dotstar/dstrader/portfolio/setup_api/TradePortfolio.java` — `/api/trade_portfolios` consumer.
  - `src/main/java/com/dotstar/dstrader/AssetReportRun.java` — gaps detection + backfill loop.
- FamilyFund cross-refs:
  - `FamilyFund/app1/family-fund-app/database/migrations/` — authoritative DDL.
  - `FamilyFund/app1/family-fund-app/app/Http/Controllers/Traits/BulkStoreTrait.php` — bitemporal close-then-insert.
  - `FamilyFund/app1/family-fund-app/app/Http/Controllers/APIv1/{AssetPrice,PortfolioAsset,TradePortfolio}APIControllerExt.php` — the endpoints dstrader hits.
  - `FamilyFund/CLAUDE.md` — backup/restore, testpool slots, deploy entry points.
- Sibling memory-bank docs (TODO — separate tickets; do not assume they exist yet): `docs/ARCHITECTURE.md` (#24), `docs/OPERATIONS.md` (#26), `docs/INTEGRATIONS.md` (#30), `docs/SECURITY.md` (#28) for `FF_API_TOKEN` handling.
