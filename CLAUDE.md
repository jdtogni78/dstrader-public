# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Test Commands

```bash
# Build
mvn clean compile
mvn clean package

# Run all tests
mvn test

# Run a specific test class
mvn test -Dtest=TestSimpleRebalanceStrategy

# Run a specific test method
mvn test -Dtest=TestSimpleRebalanceStrategy#testRebalancePlan
```

## Running the Application

```bash
# Usage: <portfolio json|API> <runtime> [opt: <tws port>]
java -cp target/classes com.dotstar.dstrader.DailyRun portfolios/portfolio.json morning

# With API source
java -cp target/classes com.dotstar.dstrader.DailyRun API morning
```

**Environment Variables:**
- `DSTRADER_DONT_EXECUTE_ORDERS` - Dry run mode (no actual orders placed)
- `DSTRADER_DONT_RUN_STRATEGY` - Skip strategy execution
- `DSTRADER_DONT_VALIDATE_TRADING_HOURS` - Run outside market hours
- `DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN` - Skip post-run account update

## Architecture Overview

DSTrader is a portfolio trading automation system that integrates with Interactive Brokers (IB) to execute trading strategies.

### Execution Flow
```
DailyRun (entry point)
    → IBWrapper (IB API connection)
    → PortfolioManager (orchestration)
        → Portfolio (state & config)
        → AccountManager (accounts, cash, positions)
        → PriceUpdateManager (real-time prices)
        → BaseStrategy (trading logic) → Plan (orders)
        → OrderExecutor (execute via IB or simulate)
```

### Key Packages

- **`com.dotstar.dstrader`** - Entry points (`DailyRun`, `AssetReportRun`) and IB wrapper
- **`portfolio.model`** - Data models: `Portfolio`, `StockInfo`, `StockOrder`, `Plan`, `RunState`
- **`portfolio.orders`** - Strategy implementations and order execution:
  - `BaseStrategy` (abstract) with factory method `getStrategy()`
  - `SimpleRebalanceStrategy`, `LinearRegressionStrategy`, `EasyQuitterStrategy`
  - `IBOrderExecutor` (live), `SimulatedOrderExecutor` (backtesting)
- **`portfolio.history`** - Price history and analysis: `HistoryManager`, `PriceCache`, `Simulator`
- **`portfolio.exceptions`** - Domain-specific exceptions (19 types)
- **`portfolio.utils`** - Utilities: `PortfolioUtils`, `TradingHours`, `SendMail`

### Test Organization

Tests are organized by execution context:
- `standalone/` - Unit tests that don't require IB connection (use mocks)
- `paper/` - Tests that require IB paper trading connection
- `live/` - Tests against live IB account
- `familyfund_dev/` - Development tests for family fund features

## Key Dependencies

- **Interactive Brokers API** - `com.ib:twsapi:10.19.03` installed into the local Maven repo from the IB-distributed `TwsApi.jar` (see `docs/SETUP.md` §"twsapi install"). Not on Maven Central.
- **Lombok** - Used extensively (`@Getter`, `@Setter`, `@Builder`, `@SneakyThrows`)
- **TestNG** - Testing framework with `@DataProvider` for parameterized tests
- **GSON** - JSON serialization with custom adapters for `LocalDate`/`LocalDateTime`
- **Log4j2** - Logging (config in `log4j2.xml`)

## Configuration Files

- `portfolios/*.json` - Portfolio definitions with asset allocations and strategy settings
- `mail.properties` - Email notification configuration
- `familyfund.properties` - Family fund settings

## IB Accounts

| Account ID | Name | Strategy |
|------------|------|----------|
| U0000003 | Dani Growth 1 | SimpleRebalance |
| U0000004 | Dani Growth 2 | LinearRegression |
| U0000005 | FamilyFund1 | SimpleRebalance |

## Project tracking

Work for this repo is tracked on the **Trading & Fund** GitHub Project board
(user-level project **#1**, shared with `dstrader-aws`, `dstrader_python`,
`DSTraderAnalysis`, `FamilyFund`).

- Board: <https://github.com/users/jdtogni78/projects/1>
- Add an issue to the board:
  ```bash
  gh issue create --repo jdtogni78/dstrader --title "..." --body "..."
  gh project item-add 1 --owner jdtogni78 --url <ISSUE_URL>
  ```
- Quick note without an issue: `gh project item-create 1 --owner jdtogni78 --title "..."`
- Open the board: `gh project view 1 --owner jdtogni78 --web`

Full setup notes: `~/dev/GITHUB_PROJECTS.md`. Managing boards via CLI needs the
`project` token scope (`gh auth refresh -s project --hostname github.com`).

