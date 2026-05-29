# Subsystem — Trading Engine

The trading engine is the daily-run loop: connect to Interactive Brokers (IB),
sync the account, run a strategy, place orders, persist run state. The entry
point is `DailyRun`; everything else is wired through `IBWrapper` and
`PortfolioManager`.

## Entry point

`com.dotstar.dstrader.DailyRun` — CLI:

```
java -cp target/classes com.dotstar.dstrader.DailyRun \
    <portfolio.json | API> <runtime> [tws_port]
```

- `<source>` is either a portfolio JSON path or the literal `API` (fetch the
  set of trade portfolios from FamilyFund).
- `<runtime>` is a free-form tag (`morning`, `midday`, ...) used only in log
  + email subjects.
- `<tws_port>` overrides the TWS socket port.

`mainRun()` — `src/main/java/com/dotstar/dstrader/DailyRun.java:46` — parses
args, reads four env-var kill switches (see *CLAUDE.md*), creates one
`IBWrapper`, then calls `runPortfolioLoop()`. Each portfolio is run via
`runDailyLoopAndSendEmail()` → `runDailyLoop()`.

| Env var | Effect | Wired at |
|---|---|---|
| `DSTRADER_DONT_EXECUTE_ORDERS` | `OrderExecutor.setDryRun(true)` — orders logged, not sent | `DailyRun.java:63,68` |
| `DSTRADER_DONT_RUN_STRATEGY` | Skip `runStrategy()` entirely | `DailyRun.java:64,344` |
| `DSTRADER_DONT_VALIDATE_TRADING_HOURS` | Skip weekend/hours/holiday checks | `DailyRun.java:65,321` |
| `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN` | Skip post-trade account refresh | `DailyRun.java:66,350` |

## Run loop (one portfolio)

`runDailyLoop()` — `DailyRun.java:294`. Linear sequence; no retries at this
layer (sub-managers retry internally).

1. **Resolve output paths** (`DailyRun.java:297-302`). Basename =
   `out/API_<accountName>` — derived from the portfolio's account name, not the
   source file path (commit `53c43e8`).
2. **Restore prior `RunState`** from `<base>.state` (`DailyRun.java:308`). On
   failure → warn, keep the fresh state.
3. **Reconnect to IB** (`DailyRun.java:316-317`).
4. **Sync accounts + prices** (`DailyRun.java:323-327`) — `AccountManager`
   updates account list + current account; `PriceUpdateManager` fills missing
   prices.
5. **Snapshot allocation** for charting (`DailyRun.java:330`,
   `captureAllocationSnapshot()` at `:225`).
6. **Pre-trade export** — CSV + JSON of the current portfolio
   (`DailyRun.java:333-334`).
7. **Run strategy** (`DailyRun.java:342-346`). `BaseStrategy.runStrategy()`
   produces a `Plan` of orders.
8. **Post-trade account refresh** (`DailyRun.java:349-361`). Scheduled one
   minute out via `updateCurrentAccountAt()`.
9. **Persist `RunState`** to `<base>.state` (`DailyRun.java:363`).
10. **Post-trade export** — CSV + JSON (`DailyRun.java:366-367`).
11. **HTML email report** via `sendPortfolioReport()` (`DailyRun.java:289`,
    builder at `:145`).

`AssetReportRun` (`src/main/java/com/dotstar/dstrader/AssetReportRun.java`) is
a parallel entry point for historical/gap reports; it shares `IBWrapper` but
not the daily loop.

## Connection lifecycle — `IBWrapper`

`IBWrapper` (`src/main/java/com/dotstar/dstrader/IBWrapper.java`) owns the
`EClientSocket` connection and the one `PortfolioManager`. Connect spawns a
daemon `EReader` plus a daemon `connThread` that calls
`reader.processMsgs()` in a loop — IB's API is event-driven, callbacks run on
that thread. `disconnect()` sets `shouldDisconnect`, calls `eDisconnect()`,
and joins the reader thread (5s timeout). `reconnect()` is idempotent —
checks `isConnected()` first.

## State machine — `RunState`

`portfolio.model.RunState` (`src/main/java/com/dotstar/dstrader/portfolio/model/RunState.java:21`).

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> STATE_RESTORED: restoreState (success)
    CREATED --> ACCOUNTS_LISTED: no prior state
    STATE_RESTORED --> ACCOUNTS_LISTED: updateAccountList
    ACCOUNTS_LISTED --> ACCOUNT_UPDATED: updateCurrentAccount + prices
    ACCOUNT_UPDATED --> PLAN_CREATED: strategy.createTradingPlan
    ACCOUNT_UPDATED --> PLAN_SKIPPED: not due / shouldRun=false
    PLAN_CREATED --> PLAN_EXECUTED: executor.placeOrder(s)
    PLAN_CREATED --> PLAN_SKIPPED: empty plan
    PLAN_CREATED --> PLAN_FAILED: exception
    PLAN_EXECUTED --> ACCOUNT_UPDATED_AFTER_TRADE: post-trade refresh
    PLAN_EXECUTED --> ACCOUNT_UPDATE_SKIPPED_AFTER_TRADE: DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN
    ACCOUNT_UPDATED_AFTER_TRADE --> [*]
    ACCOUNT_UPDATE_SKIPPED_AFTER_TRADE --> [*]
    PLAN_SKIPPED --> [*]
    PLAN_FAILED --> [*]
```

Transitions are driven by `DailyRun.runDailyLoop()` (lines 310, 324, 327,
351, 355) and `BaseStrategy.runStrategy()` (`BaseStrategy.java:82-99`).
`phase` is `transient` — it lives only in the current JVM. What persists is
the rebalance-scheduling state: `lastRebalance` (last successful rebalance
date), `rebalancePeriod` (days between rebalances, default 60), and
`allocationHistory` (last 60 daily snapshots, capped in
`addAllocationSnapshot()` at `:191`).

`calculateNextUpdate()` (`RunState.java:104`) computes the next due date from
`lastRebalance + rebalancePeriod`, snapping forward to Jan 1 if the next due
date would cross the year boundary. `isDueByDate()` (`:131`) is what
`BaseStrategy.isDueByDate()` consults to decide whether to run.

## Persistence

| Artifact | Path | Format | Lifetime |
|---|---|---|---|
| Run state | `out/API_<account>.state` | JSON (Gson, custom date adapters) | Across runs |
| Portfolio snapshot (pre/post trade) | `out/API_<account>.<YYYY-MM-DD>.{before,after}.{csv,json}` | CSV / JSON | Per-day artifact |
| Holiday cache | `exchange_holidays.json` (CWD) | JSON | Across runs (see [SUBSYSTEM_HOLIDAY_SYNC](SUBSYSTEM_HOLIDAY_SYNC.md)) |
| Per-portfolio log | `logs/<account>.log` | log4j2 | Rotated by RunReport |

`PortfolioUtils.exportAsJSONtoFile()`
(`src/main/java/com/dotstar/dstrader/portfolio/utils/PortfolioUtils.java`)
handles JSON I/O; `PortfolioUtils.outPath()` creates `out/` if missing.

## Strategy selection

`BaseStrategy.getStrategy()` (`src/main/java/com/dotstar/dstrader/portfolio/orders/BaseStrategy.java:43`)
dispatches on `portfolio.getStrategyName()`:

| `strategyName` | Class | Behavior |
|---|---|---|
| `EasyQuitter` | `EasyQuitterStrategy` | Sell-only / trailing-stop on deviation |
| `LinearRegression` | `LinearRegressionStrategy` | Trend-based buys/sells over a lookback window |
| (default — incl. `SimpleRebalance`) | `SimpleRebalanceStrategyEx` | Rebalance to target allocations; 10-min fill-or-cancel |

`runStrategy()` (`BaseStrategy.java:60`) is the common harness:
`validateTradingHours()` → `isDueByDate() || shouldRun()` → `createTradingPlan()`
→ `setOrderIds()` → `executePlan()`. Orders are sorted sells-before-buys
(`BaseStrategy.java:123-129`) and skipped individually when cash is short
(`:138`).

## Order execution

`OrderExecutor` (abstract) has two impls:

- `IBOrderExecutor` (`portfolio/orders/IBOrderExecutor.java`) — live: requests
  an order ID from TWS (`reqIds(-1)`) and submits via `EClientSocket`.
- `SimulatedOrderExecutor` (`portfolio/orders/SimulatedOrderExecutor.java`) —
  for backtesting via `Simulator`; fills orders against a `PriceCache` and
  mutates the portfolio in-process.

Selection: `IBOrderExecutor` is the default — strategies construct it in
their ctor. Backtests swap it via
`PortfolioManager.startSimulation()` →
`strategy.setExecutor(simulator.getOrderExecutor())`
(`PortfolioManager.java:71-76`). `setDryRun(true)` causes
`IBOrderExecutor.placeOrder()` to log instead of send.

## Account → strategy mapping

From `CLAUDE.md` — concrete deployments:

| Account ID | Name | Strategy |
|---|---|---|
| U0000003 | Dani Growth 1 | `SimpleRebalance` (→ `SimpleRebalanceStrategyEx`) |
| U0000004 | Dani Growth 2 | `LinearRegression` |
| U0000005 | FamilyFund1 | `SimpleRebalance` |

## Related

- [SUBSYSTEM_HOLIDAY_SYNC](SUBSYSTEM_HOLIDAY_SYNC.md) — how
  `validateTradingHours()` knows the market is closed.
- [SETUP](SETUP.md) — building, running, TWS install.
- [SECRETS](SECRETS.md) — `mail.properties`, `FF_API_TOKEN`.
- `../HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`,
  `../TEST_COVERAGE_HOLIDAY_SYNC.md` — implementation notes referenced from
  the holiday-sync doc.
