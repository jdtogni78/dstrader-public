# DSTrader — Domain Glossary

Ubiquitous-language reference (DDD) for the dstrader codebase: trading terms,
project-specific names, and disambiguations against the FamilyFund companion
app. Industry definitions follow standard finance usage (Investopedia / NYSE);
project-specific terms are sourced from the code.

Entries are grouped by topic. A term's authoritative meaning is whatever the
named class/field in `src/main/java/...` does — symbol names (not line numbers)
are used so renames are detectable.

## Bounded contexts

This repo lives in the **trade-execution** context: it owns broker connection,
live portfolio state, strategy evaluation, and order placement.

FamilyFund (the sibling repo) lives in the **fund-accounting / configuration**
context: it owns the canonical portfolio configuration (`trade_portfolios`),
beneficiary share accounting, and the holiday/price reference data.

The translation surface between the two contexts is small and explicit:
`portfolio.setup_api.TradePortfolio` (DTO inbound from FamilyFund),
`AssetReportRun` price/position/gaps posts outbound to FamilyFund, and
`HolidayManager` reading the exchange-holiday API. Section 9 disambiguates
the terms that show up in both repos with different meanings.

---

## 1. Portfolio & allocation

| Term | Meaning in dstrader | Source |
|------|---------------------|--------|
| **Portfolio** | A single trading account's full state: target weights, current positions, cash, and run history. Loaded from a `portfolios/*.json` file or fetched from FamilyFund's `trade_portfolios` API. | `portfolio.model.Portfolio` |
| **StockInfo** | The per-symbol aggregate inside a `Portfolio`: identity (symbol + `type`), configuration (`targetShare`, `deviationTrigger`), and live state (`position`, `price`). One `StockInfo` per held or targeted instrument (despite the class name, covers ETFs, mutual funds, and crypto — see `type`). | `portfolio.model.StockInfo` |
| **`position`** | Number of shares of an instrument currently held in the brokerage account. A field on `StockInfo` (`StockInfo.position`); not to be confused with the `StockInfo` itself or with FamilyFund's `PortfolioAsset` row. | `StockInfo.position` |
| **`type`** (project-side name for SecType) | Instrument classification on `StockInfo`; backed by the IB-API `Types.SecType` enum. dstrader handles `STK` (stock/ETF), `FUND` (mutual fund), `CRYPTO`. `OPT` (option) contracts can be built (`StockOptionContract`) but no live strategy uses them. | `StockInfo.type`, `StockInfo.createContract`, `OrderUtils.setQuantityFromDollarAmount` |
| **`targetShare`** | Fraction of total market value the portfolio wants to hold in a given symbol (0–1). All `targetShare`s plus `cashTarget` must sum to 1.0 (±1%); enforced in `Portfolio.validate(double)`. | `StockInfo.targetShare` |
| **`currentShare`** | Actual fraction held right now: `marketValue / portfolio.totalMarketValue`. | `StockInfo.getCurrentShare` |
| **`deviationTrigger`** | Absolute band around `targetShare` outside which a position is considered out-of-band. e.g. target 0.20, trigger 0.04 → rebalance when share drifts below 0.16 or above 0.24. | `StockInfo.needsRebalance` |
| **`cashTarget`** | Desired cash as a fraction of total market value. | `PortfolioConfig.cashTarget` |
| **`cashReserveTarget`** | Hard floor: cash never goes below `cashReserveTarget * totalMarketValue`. Must be ≤ `cashTarget`. | `PortfolioConfig.cashReserveTarget`, `Portfolio.getCashReserve` |
| **`cashAvailableForTrades`** | Cash actually free to spend: `cashValue − max(cashReserve + cashTargetValue, maxCashLastYear*)` (last term only in `MAX` mode). | `Portfolio.getCashAvailableForTrades` |
| **`maxCashLastYear`** | Highest cash balance seen over the trailing year — used as an extra lower bound on usable cash in `MAX` mode to throttle late-cycle deployment. | `Portfolio.getCashAvailableForTrades`, `PortfolioConfig.shouldUseMaxCashLastYear` |
| **`maxSingleOrder`** | Cap on any individual order's dollar size as a fraction of total market value. Enforced in `StockOrder.validateOrder`. | `PortfolioConfig.maxSingleOrder` |
| **`minimumOrder`** | Dollar floor below which an order is suppressed (default $10). | `PortfolioConfig.minimumOrder`, `OrderUtils.shouldOrder` |
| **`totalMarketValue`** | Cash + Σ (`position` × `price`) across all stocks. | `Portfolio.updateTotalMarketValue` |
| **`grossPositionValue`** | TWS-reported sum of absolute position values, cross-checked against the computed value in `validateCompleteness` (±1%). | `Portfolio.validateCompleteness` |
| **`netLiquidation`** | TWS-reported net liquidation value (cash + positions, signed), cross-checked against the computed value in `validateCompleteness`. | `Portfolio.validateCompleteness` |
| **`distanceToTarget`** | Σ ‖`currentShare` − `targetShare`‖ across all stocks plus cash. Used by `validateRebalance()` to flag "too distant" portfolios. | `Portfolio.distanceToTarget()` |
| **`alertTargetDeviation`** | Threshold above which `distanceToTarget` is considered "too distant" (default 0.1). | `Portfolio.alertTargetDeviation` |
| **AllocationSnapshot** | A dated record of every position's `currentShare` / `targetShare` / band edges / market value, persisted in `RunState.allocationHistory` and used to render per-stock band charts in the email report. | `portfolio.report.AllocationSnapshot` |

## 2. Strategies

Selected per portfolio via the JSON `strategyName` field; the `BaseStrategy.getStrategy()` factory picks the implementation. All extend `BaseStrategy`.

| Name (string in JSON) | Class | Behaviour |
|---|---|---|
| `LinearRegression` | `LinearRegressionStrategy` | Overlay using a rolling linear regression of price history (`lookbackDays`) to identify deviations from trend; `levels` config maps trigger ratios to target position and alt-symbol swaps (see `LevelInfo`). |
| `EasyQuitter` | `EasyQuitterStrategy` | Exit-on-drawdown variant — sells full position regardless of band when conditions are met. |
| anything else (incl. unset and `"SimpleRebalance"`) | `SimpleRebalanceStrategyEx` | Default fall-through. Threshold-band rebalancing: buy/sell each position back toward `targetShare` when it drifts outside `deviationTrigger`, or unconditionally on the cycle date. Uses market orders. Note: `SimpleRebalance` is documented as a name in §8 but the factory does not match on it explicitly — any unrecognised `strategyName` ends up here. |

Strategy lifecycle: `runStrategy()` calls `createTradingPlan()` → `executePlan()`. Sell orders are sorted before buys so freed cash funds buys (`BaseStrategy.executePlan`).

## 3. Orders & execution

| Term | Meaning |
|------|---------|
| **Plan** | Ordered list of `StockOrder`s for one run. `Plan.validate()` iterates and delegates to each `StockOrder.validateOrder()`. | 
| **StockOrder** | One `StockInfo` + one IB `Order`, plus accumulated `OrderUpdate` status snapshots. Enforces the `maxSingleOrder` cap in `StockOrder.validateOrder()`. | 
| **Order action** | `BUY` or `SELL` (IB `Types.Action`). |
| **Order type** | `MKT` (market) — used by SimpleRebalance/EasyQuitter via `OrderUtils.createMarketOrder()`. `TRAIL` (trailing stop) — wired in `OrderUtils.createTrailingStopOrder()` but not active in the default rebalance path. | 
| **TIF (Time-In-Force)** | `DAY` for stocks/funds; `IOC` (Immediate-or-Cancel) for crypto. Set in `OrderUtils.setTimeInForce()`. |
| **`totalQuantity`** | Share count (used for STK and SELL of FUND/CRYPTO). |
| **`cashQty`** | Dollar amount (used for BUY of FUND and CRYPTO — IB requires cash-quantity for fractional mutual-fund and crypto buys). |
| **`trailStopPrice`** | Stop trigger for trailing-stop orders; ratcheted via `OrderUtils.getStopPrice()`. |
| **Fill** | An individual broker-reported execution of (part of) a `StockOrder`. dstrader does not have a dedicated `Fill` class — fills are observed as `OrderUpdate` snapshots whose `status == Filled` and which carry `filled`, `avgFillPrice`, `lastFillPrice`. |
| **OrderUpdate** | A snapshot of IB-reported order status (filled qty, avg fill price, `whyHeld`, etc.). Many `OrderUpdate`s may accumulate per `StockOrder`. |
| **OrderStatus** (IB enum) | Lifecycle: `PendingSubmit → Submitted → Filled` (success); terminal/in-flight cancels are `Cancelled`, `ApiCancelled`, `PendingCancel`. `OrderUpdate.isOpen()` treats those three plus `Filled` as not-open; `OrderUpdate.canCancel()` treats `Cancelled`/`ApiCancelled`/`PendingCancel` as cancel-acknowledged. |
| **Dry run** | Plan is computed but no orders are placed. Set via `DSTRADER_DONT_EXECUTE_ORDERS=true` (toggles `OrderExecutor.dryRun`) or by the `SimulatedOrderExecutor` in backtesting. |
| **Fill timeout** | How long a `StockOrder` waits before `shouldCancel()` returns true. Two thresholds on `StockOrder`: `stockFillTimeout` (~minutes) for stocks/crypto, `mutualFundFillTimeout` (~days) for mutual funds, which settle EOD. | 

## 4. Run lifecycle

| Term | Meaning |
|------|---------|
| **DailyRun** | The cron entry point (`com.dotstar.dstrader.DailyRun`). Loads portfolio(s), updates from TWS, runs strategy, emails report. Invoked as `java … DailyRun <portfolio.json|API> <runtime> [tws-port]`. |
| **`runtime`** (CLI arg) | Free-form label tagging an invocation; not validated against any enum. Canonical scheduled values are `morning`, `midday`, `evening` (used in the daily-run cron). `AssetReportRun` also uses runtime tags like `position` and `price` for its scheduled price/position posts. The value appears in the email subject `[DSTrader][<runtime>] …` and log lines. |
| **AssetReportRun** | Companion entry point (`com.dotstar.dstrader.AssetReportRun`) for non-trading work: posting price/position snapshots to FamilyFund (`today` / `history` first-arg modes) and gap-detection backfill (`gaps` mode). |
| **`source`** | Free-form identifier of the originating portfolio config in FamilyFund. Set in the portfolio JSON or by the API loader; included in asset-report payloads so FamilyFund can match the update to the right `trade_portfolio`. There is no enforced convention — values like `DWG2IB` are conventional shorthand only. The seed value in `portfolios/portfolio.json` is `"DWG2IB"`. |
| **`mode`** (portfolio config) | A `PortfolioConfig` field. `MAX` enables the `maxCashLastYear` constraint on tradable cash; *anything else* (default `STD`, unset, or unknown values) falls through to standard sizing. See `PortfolioConfig.shouldUseMaxCashLastYear()`. The match is asymmetric — only `MAX` is recognised, so future modes need explicit handling. |
| **AssetReport `positionMode`** | Second CLI arg of `AssetReportRun` in `today`/`history` modes: `price` or `position` — which field gets posted to FamilyFund. (Internally the first arg is named `mode` and is `today`/`history`/`gaps`; the `price`/`position` arg is `positionMode`. Distinct concept from portfolio `mode`.) |
| **Phase** | Run state machine: `CREATED → ACCOUNTS_LISTED → ACCOUNT_UPDATED → PLAN_CREATED → PLAN_EXECUTED → ACCOUNT_UPDATED_AFTER_TRADE`. Skip / fail branches: `PLAN_SKIPPED`, `PLAN_FAILED`, `ACCOUNT_UPDATE_SKIPPED_AFTER_TRADE`, `STATE_RESTORED`. Defined in `RunState.Phase`. |
| **`rebalancePeriod`** | Days between forced rebalances (default 60). The whole year is divided into N-day cycles starting Jan 1; `RunState.calculateNextUpdate()` snaps the next rebalance to a cycle boundary. `RunState.validate()` warns (does not fail) when the value exceeds 185, since that pushes all rebalances to the start of the following year. |
| **`cycleDay`** | Days remaining until `nextUpdate`. Logged with every rebalance check. |
| **`lastRebalance`** | ISO date of the last actual rebalance; advances when `BaseStrategy.executePlan()` finishes successfully (via `runState.updateRebalanceDate()`). |
| **`isDueByDate`** | True once `processingDateTime ≥ nextUpdate` — forces a full rebalance ignoring band checks. |
| **`isRebalancedRecently`** | True if `daysSinceRebalance ≤ 10` — used to suppress duplicate-trigger alerts. |
| **`wasTooDistant`** | True if `distanceToTarget ≥ alertTargetDeviation` — reported in the email body to surface long-running drift. |
| **`processingDateTime`** | The logical "now" of this run (real wall clock in production; a simulated date in backtests). All time comparisons go through this, not `LocalDateTime.now()`. |

## 5. Price data

| Term | Meaning |
|------|---------|
| **TickType** | Subset of the IB tick-price enum we care about, defined in `portfolio.model.TickType`. Live values: `BID_PRICE` (1), `ASK_PRICE` (2), `LAST_PRICE` (4), `HIGH_PRICE` (6), `LOW_PRICE` (7), `CLOSE_PRICE` (9), `OPEN_PRICE` (14). Their `DELAYED_*` counterparts use field codes 66–76 — these are the prices returned for accounts without a real-time market-data subscription. |
| **`priceType`** | Which `TickType` produced the current `StockInfo.price`. `setPrice(double, TickType)` only accepts a new price if its tick type matches or upgrades the previous one (e.g. `DELAYED_CLOSE` → `LAST`). |
| **Mark** | Generic "current price for valuation" — in dstrader this is `StockInfo.price`, populated from the most recent acceptable `TickType` (live or delayed). |
| **Market value** | `StockInfo.getMarketValue()` = `position × price` for one symbol; `Portfolio.totalMarketValue` sums those plus cash. Used as the mark-to-market value of the portfolio. |
| **NAV** (Net Asset Value) | Standard finance term: portfolio value per share. dstrader does not compute a per-share NAV itself — it reports the broker-side `netLiquidation` (which corresponds to total NAV of the IB account) and ships price/position snapshots so FamilyFund can compute its own fund-share NAV. The fund-share NAV lives in the FamilyFund context, not here. |
| **PriceCache** | In-memory cache of historical bars keyed by symbol + date (`portfolio.history.PriceCache`). |
| **`historyType`** | Which IB historical-data field to fetch (`TRADES` by default; `MIDPOINT`, `ADJUSTED_LAST` are commented alternatives in `HistoryManager`). |
| **`lookbackDays`** | History window the strategy reads (LinearRegression uses this for its regression). |
| **Multiplier** | `StockInfo.multiplier` — synthetic price-change amplifier used only in simulation (`adjustMultiplier`) to model leveraged-ETF behaviour without altering the displayed price. |

## 6. Calendar & exchanges

| Term | Meaning |
|------|---------|
| **NYSE** | New York Stock Exchange; the default exchange for trading-hours and holiday checks (`TradingHours.validateHolidays`). Hours: 09:30–16:00 America/New_York. |
| **SMART / ARCA** | IB order-routing exchange (`SMART`) and primary listing exchange (`ARCA`) used when constructing stock contracts (`StockInfo.StockContract`). |
| **FUNDSERV** | IB exchange code for mutual-fund (`FUND`) contracts (`StockInfo.MutualFund`). |
| **PAXOS** | IB-supported crypto exchange (`StockInfo.CryptoContract`). Note: crypto contracts set `exchange("PAXOS")` directly, not `SMART`. |
| **HolidayManager** | Singleton that answers `isHoliday(date, exchange)` with a three-tier fallback: FamilyFund API → local `exchange_holidays.json` → programmatic defaults. Caches per-exchange/per-year. The programmatic-defaults tier is **NYSE-only** (`HolidayDataGenerator.generateNYSEHolidays`); any other exchange that exhausts the first two tiers throws. |
| **Holiday API endpoint** | `GET <BASE_URL>/api/exchange_holidays/<EXCHANGE>/<YEAR>` against FamilyFund. `BASE_URL` is derived in `HolidayAPIClient.getBaseUrl()` from the `familyfund.price_url` property (everything before `/api/`). |
| **`exchange_holidays.json`** | On-disk holiday cache, refreshed by `com.dotstar.dstrader.RefreshHolidays`. |
| **Gap** | A past trading day for which FamilyFund has no price record. Detected by the `AssetReportRun gaps` mode against the FamilyFund `/api/asset_prices/gaps` endpoint and backfilled by replaying `today price` runs for those dates. |
| **`GAP_ALERT_THRESHOLD`** | Env var: number of remaining past-day gaps after backfill above which an alert email fires (default 0). |

## 7. IB / TWS terminology

| Term | Meaning |
|------|---------|
| **IB** | Interactive Brokers — the broker dstrader trades through. |
| **TWS** | Trader Workstation, IB's desktop client. Hosts the IB API socket (port 7497 live; 4002 paper/IB Gateway). |
| **IB Gateway** | Headless equivalent of TWS used in the containerized prod deploy (`dstrader-docker`). |
| **`twsapi` 10.19.03** | The IB Java client. Distributed as `TwsApi.jar` and side-loaded into the local Maven repo (not on Maven Central) — see `docs/SETUP.md`. |
| **Account ID** | IB account identifier. Paper accounts begin with `DU` (e.g. `DU0000001`); live accounts begin with `U` (e.g. `U0000003`). One DSTrader process can drive multiple accounts in one run, one portfolio per account. |
| **Contract** | IB's struct for an instrument (symbol + secType + exchange + currency). Built per-`StockInfo` by `createContract()`. |
| **`whyHeld`** | IB-reported reason an order is sitting un-filled (e.g. liquidity, child-order). Carried on `OrderUpdate`. |
| **`UNDEF_DOUBLE`** | IB sentinel for "no value" (`1.7976931348623157E308`). `OrderUtils.isUndef()` checks against it; never compare directly. |

## 8. Project-specific names

### Strategy names (string IDs in portfolio JSON)
- `SimpleRebalance` (or omitted) — band-rebalance, default
- `LinearRegression` — regression overlay
- `EasyQuitter` — exit-on-drawdown

### Portfolio modes
- `STD` — standard cash sizing
- `MAX` — also throttles against `maxCashLastYear`

### Asset-report modes (CLI of `AssetReportRun`)
- `today` — post current snapshot
- `history` — replay over a date range
- `gaps` — detect and backfill missing FamilyFund prices

### Portfolio nicknames in production
See the **IB Accounts** table in [`CLAUDE.md`](../CLAUDE.md) for the live account → nickname → strategy mapping. (Kept single-sourced there to avoid drift; this doc would have to re-edit on every account change.) The nicknames are sometimes used as shorthand for the `source` field that round-trips with FamilyFund's `trade_portfolios` records.

### Sample portfolio files (`portfolios/*.json`)
- `portfolio.json` — example SimpleRebalance config (paper account `DU0000001`)
- `port_lr.json` — LinearRegression with `levels` map (alt-symbol swap example: SOXL → SPXL at trigger ≥ 1.30)
- `portfolio_growth.json` / `portfolio_growth_simple.json` — leveraged-ETF growth allocations (SPXL/SOXL/TECL)
- `portfolio_cash.json` — all-cash baseline
- `portfolio1.json`, `portfolio3.json` — historical variants

### Dry-run / safety env vars
- `DSTRADER_DONT_EXECUTE_ORDERS` — compute the plan; do not place orders
- `DSTRADER_DONT_RUN_STRATEGY` — skip strategy entirely
- `DSTRADER_DONT_VALIDATE_TRADING_HOURS` — run outside market hours
- `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN` — skip post-trade account refresh

## 9. Disambiguation — dstrader vs FamilyFund

Several words show up in both repos with different meanings. When reading
cross-repo code or PRs, the table below resolves which entity is meant.

| Term | In dstrader (this repo) | In FamilyFund |
|------|-------------------------|---------------|
| **Portfolio** | A trading account's full live state — symbols, target weights, current positions, cash. Class `portfolio.model.Portfolio`. One per IB account. | `Portfolio` eloquent model — a fund-side container of `PortfolioAsset` rows; a configuration record, not live broker state. |
| **TradePortfolio** | DTO loaded from the FamilyFund `trade_portfolios` API (`portfolio.setup_api.TradePortfolio`) — the wire shape, mapped to a `Portfolio` by `Portfolio.createPortfolioFromAPI()`. | The Eloquent `TradePortfolio` model: the canonical FamilyFund record that defines a portfolio's target weights and which dstrader fetches. |
| **StockInfo / PortfolioAsset** | `StockInfo` — the per-symbol aggregate (`symbol`, `type`, `targetShare`, `deviationTrigger`, live `position`, live `price`). | `PortfolioAsset` — the per-symbol row on a `Portfolio` carrying the same shape (`target_share`, `deviation_trigger`, target balance, etc.). The structural twin of `StockInfo` on the FamilyFund side; what dstrader's bulk position/price updates write into. |
| **Position** | `StockInfo.position` — share count of an instrument in the brokerage account. | The held quantity on a `PortfolioAsset` row (FamilyFund tracks fund-side accounting, not the raw broker position). |
| **Share** | Two senses: (a) fraction of portfolio value held in a symbol (`targetShare` / `currentShare`); (b) shares of stock (`position`). Context disambiguates. | "Fund share" — a unit of ownership in the family fund, **not** a stock share. A beneficiary holds fund shares; the fund holds stock positions. See `Transactions.md` in FamilyFund. |
| **Fund** | The `FUND` value of `Types.SecType` — a mutual fund as an instrument. | The `Fund` model — the family-fund entity itself (the legal/conceptual fund). |
| **Account** | An IB brokerage account identified by account ID (`U…` live, `DU…` paper). | The `Account` model — a beneficiary or fund-internal accounting account holding fund shares (see `Transactions.md` → Fund Account, Beneficiary Account). |
| **Asset** | Not a first-class term; instruments are `StockInfo`s. | The `Asset` model — a tradable instrument's reference-data row; `AssetPrice` records its history. dstrader posts to the `asset_prices_bulk_update` and `portfolio_assets_bulk_update` endpoints via `HTTPUtils`. |
| **Transaction** | Loosely, an order fill. No `Transaction` class. | The `Transaction` model — fund-share movements between fund and beneficiary accounts (Fund Investment, Match, Distribution, etc.). |
| **`source`** | Free-form label on a `Portfolio` identifying the upstream config. | The corresponding column on `trade_portfolios` — round-trips with dstrader. |

Cross-repo data flow at a glance:

```mermaid
graph LR
    FF[(FamilyFund DB)] -->|GET /api/trade_portfolios| TPA[TradePortfolio DTO]
    TPA -->|Portfolio.createPortfolioFromAPI| P[Portfolio]
    P -->|strategy| PLAN[Plan]
    PLAN -->|IBOrderExecutor| IB[(Interactive Brokers / TWS)]
    P -->|AssetReportRun today price/position| FFP[POST asset_prices_bulk_update / portfolio_assets_bulk_update]
    FFP --> FF
    P -->|AssetReportRun gaps| FFG[GET /api/asset_prices/gaps]
    FFG --> FF
    HM[HolidayManager] -->|GET /api/exchange_holidays/EXCHANGE/YEAR| FF
```

---

## See also

- `docs/SETUP.md` — environment setup
- `docs/SECRETS.md` — secrets handling
- `CLAUDE.md` — architecture overview and IB account table
- `Investments.md` — investment thesis behind the default leveraged-ETF allocations
- `EXCHANGE_HOLIDAY_DATA_SOURCES.md`, `HOLIDAY_MANAGEMENT_IMPLEMENTATION.md`, `TRADING_CALENDAR_SETUP.md` — calendar subsystem deep-dives
- FamilyFund repo `Transactions.md` — the fund-share / beneficiary-account model
- Industry references: [Investopedia](https://www.investopedia.com/), NYSE [hours & calendars](https://www.nyse.com/markets/hours-calendars), [IB API docs](https://interactivebrokers.github.io/tws-api/)
