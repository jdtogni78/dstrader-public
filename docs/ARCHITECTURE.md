# DSTrader — Architecture

C4-inspired view (context + container + runtime) of the DSTrader portfolio
rebalancing engine. Pairs with [`SETUP.md`](SETUP.md) (build/run),
[`SECRETS.md`](SECRETS.md) (credential surface), and the per-package overview
in [`../CLAUDE.md`](../CLAUDE.md).

**arc42 mapping.** §1 covers Context & Scope. §2 covers Building Block View
(L2). §3 covers Technical Context / Constraints. §4 is Runtime View. §5 is
Deployment View. §6 is Crosscutting Concepts. §7 is Risks & Tech Debt.
Quality goals and detailed component-level views (arc42 §5) are intentionally
deferred to the per-subsystem memory-bank docs.

## 1. System context (C4 L1)

DSTrader is a batch Java process. A scheduler (cron / `dstrader-docker`)
fires it once per "runtime" (morning / midday / afternoon); it talks to a
local Interactive Brokers TWS or IB Gateway, optionally calls the FamilyFund
web API for portfolio config and price/position writebacks, and emails an
HTML report.

```mermaid
flowchart LR
  user[Operator / email recipient]
  cron[Scheduler<br/>cron / dstrader-docker]

  subgraph dst[DSTrader system]
    direction TB
    app[DSTrader Java CLI<br/>fat-jar entry points]
  end

  tws[IB TWS / IB Gateway<br/>localhost:7497 / 4002]
  ib[Interactive Brokers<br/>broker + market data]
  ff[FamilyFund web app<br/>API /api/*]
  ffdb[(FamilyFund DB<br/>MariaDB)]
  hol[Holiday API<br/>FamilyFund /api/*]
  smtp[Gmail SMTP]

  cron --> app
  app <-->|TCP, IB API 10.19.03| tws
  tws <--> ib
  app -->|HTTP(S) + Bearer<br/>portfolios, prices, positions, gaps| ff
  ff --- ffdb
  app -->|HTTP GET| hol
  app -->|SMTP+TLS| smtp --> user
```

External actors / systems:

- **Operator** — runs / monitors via cron + email; configures portfolios.
- **Interactive Brokers** — broker of record; reached only via a local TWS /
  IB Gateway.
- **FamilyFund** (`jdtogni78/FamilyFund`) — sibling Laravel app and its
  MariaDB store. Source of truth for portfolio definitions when source `API`
  is used (`TradePortfolio.getAllTradePortfolios`, see
  `setup_api/TradePortfolio.java`); sink for asset-report price/position
  writes (`AssetReportRun`, `HTTPUtils.sendPost`). DSTrader does **not**
  connect to the DB directly — only through the API.
- **Holiday API** — hosted under the same FamilyFund base URL. Three-tier
  load: API → local `exchange_holidays.json` → generated NYSE-only dates via
  `HolidayDataGenerator.generateNYSEHolidays` (see `HolidayManager.java`).
- **SMTP** — Gmail; configured via `mail.properties` (see `SendMail.java`).

Local endpoints from `familyfund.properties:1-4`
(`http://localhost:3000/api/...`); production may terminate HTTPS upstream
(handled outside this repo by the deploy layer).

## 2. Containers (C4 L2)

DSTrader itself ships as a single shaded fat-jar (`maven-shade-plugin`,
mainClass `com.dotstar.dstrader.DailyRun`, see `pom.xml:179-180` and
`pom.xml:196`). It exposes three distinct CLI entry points within that
jar — they are *not* separate deployables, but they are separate operational
roles, so they are listed as components below.

| Container / role | Process | Role |
|---|---|---|
| **DSTrader Java CLI** (one deployable) | Fresh JVM per invocation | Hosts all three entry points below. Working dir = repo root for local; container working dir for prod. |
| ├ Trading engine entry | `DailyRun` `main` | Per-runtime: pulls account state from IB, computes a `Plan`, places orders, emits HTML email + JSON state. |
| ├ Asset / history reporter entry | `AssetReportRun` `main` | Backfills price/position history into FamilyFund (`history`, `today`, `gaps` modes — see `AssetReportRun.java`). |
| └ Holiday refresher entry | `RefreshHolidays` `main` | One-off CLI to repopulate `exchange_holidays.json` (`RefreshHolidays.java`). |
| **Scheduler** | cron on host **or** the `dstrader-docker` container entrypoint | Invokes the entry points with a `runtime` arg (`morning`/`midday`/`afternoon`). No long-lived JVM. |
| **IB TWS / IB Gateway** | Separate desktop / container process | Local TCP gateway to IB. Port 4002 = IB Gateway paper, 7497 = TWS live (`IBWrapper.java:56-57`). Host hard-coded to `127.0.0.1`. |
| **FamilyFund web app + DB** | External Laravel service + MariaDB | Reached at `familyfund.<mode>_url` from `familyfund.properties`; auth via `FF_API_TOKEN` Bearer (Sanctum, `HTTPUtils.java:35-45`). DB is owned by FamilyFund — DSTrader only sees it through the API. |
| **SMTP / Gmail** | External | Receives outbound notification mail. Configured via `mail.properties` (`SendMail.java:31-38`); send path `SendMail.sendMail` / `SendMail.sendHtmlMailWithInlineImages`. |
| **On-disk working state** | Local filesystem | Runtime-generated under the CWD (none of these paths are committed): `out/<account>.state` (JSON `RunState`, see `PortfolioManager.exportState`), per-day `before/after` CSV+JSON snapshots, `logs/dstrader.log`, `logs/tws.log`, `logs/chart-<acct>-<sym>.png`, and `exchange_holidays.json`. Required local config files (also not committed): `mail.properties` (secret) and a populated `familyfund.properties` token. |

`DailyRun` is internally orchestrated by `PortfolioManager`
(`portfolio/PortfolioManager.java`) which wires four collaborators:
`AccountManager`, `PriceUpdateManager`, `BaseStrategy` (factory-selected per
portfolio's `strategyName`, see `BaseStrategy.getStrategy`), and an
`OrderExecutor` (`IBOrderExecutor` live vs `SimulatedOrderExecutor` for
backtests). Strategy + executor are pluggable — the same flow drives the
`Simulator` used by historical backtests.

## 3. Tech stack & constraints

Authoritative source: [`pom.xml`](../pom.xml).

| Layer | Tech | Version | Source |
|---|---|---|---|
| Language / target | Java | 21 (source+target) | `pom.xml:13-14` |
| Build | Maven + `maven-compiler-plugin`, `maven-shade-plugin`, `maven-surefire-plugin`, `git-commit-id-maven-plugin`, `jacoco-maven-plugin` | 3.13.0 / 3.5.1 / 2.15 / 7.0.0 / 0.8.11 | `pom.xml` |
| Code-gen | Lombok | 1.18.34 (JDK 21 only — see SETUP.md) | `pom.xml:29` |
| Broker API | `com.ib:twsapi` | 10.19.03 (locally installed; not on Maven Central) | `pom.xml:22-24` |
| JSON | GSON + org.json | 2.10.1 / 20240303 | `pom.xml:33-43` |
| HTTP client (FamilyFund) | `org.apache.httpcomponents:httpclient` | 4.5.14 | `pom.xml:91-94` |
| Charts | JFreeChart | 1.5.4 | `pom.xml:46-49` |
| Logging | Log4j2 (config: [`log4j2.xml`](../log4j2.xml)) | 2.20.0 | `pom.xml:51-55` |
| Email | `javax.mail` | 1.4.7 | `pom.xml:77-81` |
| Math | `commons-math3` (linear regression) | 3.6.1 | `pom.xml:102-106` |
| CSV / IO | `commons-csv`, `commons-io` | 1.10.0 / 2.18.0 | `pom.xml:72-75`, `pom.xml:108-112` |
| Tests | TestNG + Mockito + slf4j-simple (test) + JetBrains annotations | 7.7.0 / 5.14.2 / 2.0.5 / 24.0.1 | `pom.xml:64-101`, `pom.xml:83-88` |

Packaged artifact: `target/DSTrader.jar` (shaded fat jar). Build artifact
version: `1.3` (`pom.xml:10`).

**Hard constraints:**

- Must run on JDK 21 (Lombok 1.18.34 fails on JDK 24+ — see SETUP.md).
- TWS / IB Gateway must be reachable on `127.0.0.1` at the configured port.
- `com.ib:twsapi` is not on Maven Central; the matching `TwsApi.jar` must be
  installed into the local `~/.m2` once per machine.
- Working directory at launch must contain `familyfund.properties`,
  `mail.properties` (when email is wanted), `log4j2.xml`, and
  `exchange_holidays.json` — all resolved relative to CWD.

## 4. End-to-end trade — runtime view

One scheduled "morning" run of `DailyRun` against an `API`-source portfolio
that yields exactly one buy order.

```mermaid
sequenceDiagram
  autonumber
  participant Cron as Scheduler
  participant DR as DailyRun
  participant FF as FamilyFund API
  participant PM as PortfolioManager
  participant AM as AccountManager
  participant PUM as PriceUpdateManager
  participant ST as BaseStrategy<br/>(SimpleRebalanceEx)
  participant EX as IBOrderExecutor
  participant IB as IB TWS
  participant FS as out/ + logs/
  participant SMTP as Gmail SMTP

  Cron->>DR: java ... DailyRun API morning
  DR->>FF: GET /api/trade_portfolios/ (Bearer)
  FF-->>DR: TradePortfolio[]
  loop each portfolio
    DR->>PM: setPortfolio(p)
    DR->>PM: restoreState(out/<acct>.state)
    DR->>IB: eConnect(127.0.0.1, 4002/7497)
    DR->>AM: updateAccountList / updateCurrentAccount
    AM->>IB: reqAccountUpdates
    IB-->>AM: account values, positions
    DR->>PUM: updateMissingPrices
    PUM->>IB: reqMktData (marketDataType walks 1→2→3:<br/>live → frozen → delayed)
    IB-->>PUM: tickPrice
    DR->>ST: runStrategy
    ST->>ST: validateTradingHours (NYSE 9:30–16:00 ET, weekends/holidays)
    ST->>ST: createTradingPlan → Plan(orders)
    ST->>EX: canPlaceOrder / placeOrder (SELLs first, then BUYs)
    EX->>IB: reqIds / placeOrder
    IB-->>EX: orderStatus (Submitted→Filled)
    DR->>AM: updateCurrentAccountAt(now+1m)
    DR->>PM: exportState(out/<acct>.state)
    DR->>FS: write *.before/after.csv+json, charts, logs
    DR->>SMTP: sendHtmlMailWithInlineImages
  end
  DR->>IB: eDisconnect
```

Notes on the flow:

- **Dry-run gates** (env vars, read in `DailyRun.mainRun`) short-circuit
  individual steps: `DSTRADER_DONT_EXECUTE_ORDERS`,
  `DSTRADER_DONT_RUN_STRATEGY`, `DSTRADER_DONT_VALIDATE_TRADING_HOURS`,
  `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN`.
- **Phase machine.** `RunState.Phase` (`RunState.java:24-45`) —
  `CREATED → STATE_RESTORED → ACCOUNTS_LISTED → ACCOUNT_UPDATED → PLAN_CREATED
  → PLAN_EXECUTED → ACCOUNT_UPDATED_AFTER_TRADE` (with `PLAN_SKIPPED` /
  `PLAN_FAILED` branches). The phase field itself is `transient`
  (`RunState.java:46`) — only `lastRebalance`, `processingDateTimeString`,
  `rebalancePeriod`, and `allocationHistory` are persisted to the
  `out/<account>.state` JSON file.
- **Sells before buys.** `BaseStrategy.executePlan` sorts SELL orders ahead
  of BUY (`BaseStrategy.java:122-129`) to free cash.
- **Crypto guard.** `IBOrderExecutor.validateCryptoOrder`
  (`IBOrderExecutor.java:58`) rejects `SMART`-routed crypto pre-submit
  because IB silently drops those.
- **Email gate.** Email only fires if `portfolio.neededUpdate()` is true OR
  status is non-`Success` (`DailyRun.sendPortfolioReport`) — no-op runs are
  quiet.
- **Fill-or-cancel** (`SimpleRebalanceStrategyEx.fillOrCancel`,
  `SimpleRebalanceStrategyEx.java:22`) is implemented but is not wired
  into the live `runStrategy` path today; the live path just places orders
  and the next runtime's account update observes their status. See §7.

## 5. Deployment shape

- **Local dev.** Fresh JVM per invocation: `java -cp target/classes
  com.dotstar.dstrader.DailyRun portfolios/portfolio.json morning`. CWD =
  repo root.
- **Production.** Containerized via `jdtogni78/dstrader-docker`, which
  bundles this jar + a TWS install + the MariaDB-backed FamilyFund app, with
  cron in the container firing `DailyRun` / `AssetReportRun` at the three
  runtimes. Secrets are materialized from a SOPS+age bundle at container
  start (see [`SECRETS.md`](SECRETS.md)); the Java app itself reads plain
  files / env vars.
- **AWS glue.** `jdtogni78/dstrader-docker` deploys the docker stack; out of
  scope for this doc.

## 6. Cross-cutting concerns

- **No shared mutable state across runs** beyond `out/<account>.state` and
  the `exchange_holidays.json` cache — each runtime is idempotent w.r.t.
  process state and can be safely re-run after a crash.
- **Retries are local.** `PortfolioUtils.waitAndRetry` wraps async IB
  callbacks; `AccountManager.updateCurrentAccount` retries 3×
  (`AccountManager.java:43-57`); price fetch walks `marketDataType` 1→2→3
  (live → frozen → delayed; loop bound `datatype < 4` in
  `PriceUpdateManager.updateMissingPrices`, `PriceUpdateManager.java:49`).
- **Validation guardrails.** `TradingHours.validateTradingHours` blocks
  weekends, off-hours, and known NYSE holidays. The `2028-01-01` cliff
  (`TradingHours.java:14-17`) logs an error and returns — it does **not**
  by itself stop trading; the surrounding holiday lookup must still flag
  any date past the table.
- **Observability.** Two log streams (`logs/dstrader.log`, `logs/tws.log`) +
  `RunReport`'s per-portfolio in-memory error/warn buffer, attached to the
  HTML email and surfaced as a `Status` line.

## 7. Risks & known drift points

- `fillOrCancel` is dead code in the main `executePlan` path (see §4) —
  cancel logic exists but is not invoked. TODO(verify): intended for a
  follow-up wire-up, or to be removed.
- `BuildInfo` reads its version + git SHA from `build-info.properties`,
  filtered at Maven build (`pom.xml:119-125`); keep that resource in sync
  if the build is restructured.
- Holiday table review cliff is `2028-01-01` (`TradingHours.java:14`); bump
  when refreshing.
- TWS API version is pinned in `pom.xml` (`10.19.03`, `pom.xml:22-24`) and
  must match the `TwsApi.jar` installed locally — see SETUP.md.
- The hard-coded SMTP recipient list (`redacted2@users.noreply` in
  `DailyRun` and `AssetReportRun`) is a deliberate redaction; the real list
  is held in the private deploy repo.
- The `host` for IB is hard-coded to `127.0.0.1` (`IBWrapper.java:116`);
  any remote-TWS use needs a code change.

TODO(scope-clarify): C4 L3 (component) and L4 (code) views are intentionally
omitted — covered by the per-subsystem memory-bank docs (separate tickets).
