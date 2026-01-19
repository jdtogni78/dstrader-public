# Coverage Improvement Plan

**Goal:** Achieve 70%+ line coverage for all classes
**Current Status:** 42% of classes at 70%+
**Last Updated:** 2026-01-18

## Progress Tracker

Work through this list from top to bottom. Mark `[x]` when complete.

| # | Status | Coverage | Lines Needed | Class | Package | Notes |
|---|--------|----------|--------------|-------|---------|-------|
| 1 | [x] | 71.5% | 0 | HtmlEmailBuilder | portfolio.report | Fixed test, now at 71.5% |
| 2 | [ ] | 0.0% | +175 | AllocationBandChartGenerator | portfolio.report | JFreeChart mocks |
| 3 | [ ] | 0.0% | +166 | AssetReportRun | entry point | Needs IB mock |
| 4 | [ ] | 0.0% | +150 | DailyRun | entry point | Needs IB mock |
| 5 | [ ] | 0.0% | +145 | TestEmailSender | portfolio.report | Email mocks |
| 6 | [ ] | 0.0% | +101 | ReportDataCollector | portfolio.report | Data aggregation |
| 7 | [ ] | 0.0% | +77 | LinearRegressionRunner | portfolio.orders | Strategy runner |
| 8 | [ ] | 0.0% | +38 | MultiPortfolioRunner | portfolio.history | Multi-portfolio |
| 9 | [ ] | 0.0% | +33 | HTTPUtils | portfolio.utils | HTTP mocks |
| 10 | [ ] | 0.0% | +14 | PortfolioLogManager | portfolio.report | Logging |
| 11 | [ ] | 0.0% | +14 | BuildInfo | entry point | Git info |
| 12 | [ ] | 0.0% | +10 | RefreshHolidays | entry point | Holiday refresh |
| 13 | [ ] | 0.0% | +9 | TradePortfolio | portfolio.setup_api | API setup |
| 14 | [ ] | 0.0% | +8 | OrderStatusController.PlacedOrderInfo | portfolio.orders | Inner class |
| 15 | [ ] | 0.0% | +7 | AssetReportHistoryManager | portfolio.history | History mgr |
| 16 | [ ] | 0.0% | +4 | GapsResponse | portfolio.model | Model class |
| 17 | [ ] | 0.0% | +3 | OrderData | portfolio.report | Data class |
| 18 | [ ] | 0.0% | +3 | StockAllocationData | portfolio.report | Data class |
| 19 | [x] | 0.0% | +2 | InvalidOrderTypeException | portfolio.exceptions | Done: TestExceptions.java |
| 20 | [x] | 0.0% | +2 | CannotCreateStockInfo | portfolio.exceptions | Done: TestExceptions.java |
| 21 | [ ] | 0.0% | +2 | MultiPortfolioHistoryChart | portfolio.history | Chart class |
| 22 | [ ] | 0.0% | +1 | PortfolioHistoryChart | portfolio.history | Chart class |
| 23 | [x] | 0.0% | +1 | NoPriceException | portfolio.exceptions | Done: TestExceptions.java |
| 24 | [x] | 0.0% | +1 | NoAccountException | portfolio.exceptions | Done: TestExceptions.java |
| 25 | [x] | 0.0% | +1 | MissingSymbolException | portfolio.exceptions | Done: TestExceptions.java |
| 26 | [x] | 0.0% | +1 | APIException | portfolio.exceptions | Done: TestExceptions.java |
| 27 | [x] | 0.0% | +1 | IncompleteAccountException | portfolio.exceptions | Done: TestExceptions.java |
| 28 | [x] | 0.0% | +1 | InsufficientCashException | portfolio.exceptions | Done: TestExceptions.java |
| 29 | [x] | 0.0% | +1 | OrderIdException | portfolio.exceptions | Done: TestExceptions.java |
| 30 | [x] | 0.0% | +1 | OrderException | portfolio.exceptions | Done: TestExceptions.java |
| 31 | [x] | 0.0% | +1 | NoPortfolioException | portfolio.exceptions | Done: TestExceptions.java |
| 32 | [ ] | 6.1% | +104 | SendMail | portfolio.utils | Email, mock SMTP |
| 33 | [ ] | 6.7% | +38 | IBOrderExecutor | portfolio.orders | Needs IB mock |
| 34 | [ ] | 7.3% | +25 | RebalanceHistoryManager | portfolio.history | History mgr |
| 35 | [ ] | 11.1% | +15 | SimpleRebalanceStrategyEx | portfolio.orders | Strategy ext |
| 36 | [ ] | 11.1% | +5 | LocalDateAdapter | portfolio.utils.json | JSON adapter |
| 37 | [ ] | 11.1% | +5 | LocalDateTimeAdapter | portfolio.utils.json | JSON adapter |
| 38 | [ ] | 13.1% | +34 | PriceUpdateManager | portfolio | Price updates |
| 39 | [ ] | 27.3% | +9 | Simulator | portfolio.history | Simulation |
| 40 | [ ] | 28.0% | +158 | IBWrapper | entry point | Needs IB paper |
| 41 | [ ] | 30.4% | +81 | HistoryManager | portfolio.history | Complex |
| 42 | [ ] | 34.3% | +47 | DSChart | portfolio.history | Charting |
| 43 | [ ] | 34.9% | +59 | OrderStatusController | portfolio.orders | Order tracking |
| 44 | [ ] | 38.8% | +91 | Portfolio | portfolio.model | Core model |
| 45 | [ ] | 48.6% | +7 | OrderExecutor | portfolio.orders | Base executor |
| 46 | [x] | 50.0% | +0 | RunnableException | portfolio.exceptions | Done: TestExceptions.java |
| 47 | [x] | 50.0% | +0 | ConfigurationException | portfolio.exceptions | Already OK |
| 48 | [ ] | 52.6% | +6 | RunReport | entry point | Reporting |
| 49 | [ ] | 54.3% | +11 | EasyQuitterStrategy | portfolio.orders | Strategy |
| 50 | [ ] | 56.9% | +21 | AccountManager | portfolio | Account mgmt |
| 51 | [x] | 57.1% | +0 | OrderUpdate | portfolio.model | Already OK |
| 52 | [ ] | 60.5% | +14 | StockInfo | portfolio.model | Stock info |
| 53 | [ ] | 61.8% | +9 | PortfolioUtils | portfolio.utils | Utilities |
| 54 | [ ] | 63.8% | +2 | PortfolioConfig | portfolio.model | Config |
| 55 | [ ] | 64.4% | +4 | RunState | portfolio.model | Run state |
| 56 | [ ] | 65.8% | +1 | PortfolioManager | portfolio | Manager |
| 57 | [ ] | 66.7% | +1 | PortfolioHistory | portfolio.history | History |

## Quick Wins (Start Here)

### Batch 1: Exceptions (13 classes, ~15 lines total)
All exception classes at 0% - create `TestExceptions.java`:
```java
// Just instantiate each exception to get coverage
@Test void testNoPriceException() { new NoPriceException("test"); }
@Test void testNoAccountException() { new NoAccountException("test"); }
// ... etc
```

### Batch 2: Simple Data Classes (4 classes, ~13 lines)
- GapsResponse, OrderData, StockAllocationData, PortfolioHistoryChart

### Batch 3: JSON Adapters (2 classes, ~10 lines)
- LocalDateAdapter, LocalDateTimeAdapter - test serialize/deserialize

## Commands

```bash
# Run tests with coverage
mvn clean test -Dtest="com.dotstar.dstrader.standalone.**" jacoco:report

# View coverage report
open target/site/jacoco/index.html

# Run specific test
mvn test -Dtest="TestClassName#methodName"
```

## Log

| Date | Classes Done | Coverage Before | Coverage After |
|------|--------------|-----------------|----------------|
| 2026-01-18 | Initial | 42% at 70%+ | - |
| 2026-01-18 | 11 exceptions | - | TestExceptions.java added |
| 2026-01-18 | HtmlEmailBuilder | 0% → 71.5% | Fixed test setup, now passing |

