# Coverage Improvement Plan

**Goal:** Achieve 70%+ line coverage for all classes
**Current Status:** 56.0% of classes at 70%+ (47/84)
**Last Updated:** 2026-01-19

## Progress Tracker

Work through this list from top to bottom. Mark `[x]` when complete.

| # | Status | Coverage | Lines Needed | Class | Package | Notes |
|---|--------|----------|--------------|-------|---------|-------|
| 1 | [x] | 71.5% | 0 | HtmlEmailBuilder | portfolio.report | Fixed test, now at 71.5% |
| 2 | [x] | 100% | 0 | GapsResponse | portfolio.model | TestSmallClasses.java |
| 3 | [x] | 100% | 0 | PortfolioHistoryChart | portfolio.history | TestSmallClasses.java |
| 4 | [x] | 100% | 0 | MultiPortfolioHistoryChart | portfolio.history | TestSmallClasses.java |
| 5 | [x] | 100% | 0 | PlacedOrderInfo | portfolio.orders | TestSmallClasses.java |
| 6 | [x] | 100% | 0 | LocalDateAdapter | portfolio.utils.json | TestJsonAdapters.java |
| 7 | [x] | 100% | 0 | LocalDateTimeAdapter | portfolio.utils.json | TestJsonAdapters.java |
| 8 | [x] | 100% | 0 | All exceptions (19 classes) | portfolio.exceptions | TestExceptions.java |

### Classes Still Below 70%

| # | Coverage | Lines Needed | Class | Package | Difficulty |
|---|----------|--------------|-------|---------|------------|
| 1 | 0.0% | +11 | AssetReportHistoryManager | portfolio.history | High - needs IBWrapper |
| 2 | 0.0% | +14 | TradePortfolio | portfolio.setup_api | High - needs HTTP mock |
| 3 | 0.0% | +15 | RefreshHolidays | root | Medium - entry point |
| 4 | 0.0% | +20 | BuildInfo | root | Medium - git info |
| 5 | 0.0% | +20 | PortfolioLogManager | portfolio.report | Medium - logging |
| 6 | 0.0% | +48 | HTTPUtils | portfolio.utils | High - HTTP mock |
| 7 | 0.0% | +55 | MultiPortfolioRunner | portfolio.history | High - complex runner |
| 8 | 0.0% | +111 | LinearRegressionRunner | portfolio.orders | High - strategy runner |
| 9 | 0.0% | +208 | TestEmailSender | portfolio.report | High - email mock |
| 10 | 0.0% | +215 | DailyRun | root | High - main entry point |
| 11 | 0.0% | +238 | AssetReportRun | root | High - main entry point |
| 12 | 6.1% | +104 | SendMail | portfolio.utils | High - SMTP mock |
| 13 | 6.7% | +38 | IBOrderExecutor | portfolio.orders | High - needs IB |
| 14 | 7.3% | +25 | RebalanceHistoryManager | portfolio.history | High - needs IB |
| 15 | 11.1% | +15 | SimpleRebalanceStrategyEx | portfolio.orders | Medium |
| 16 | 13.1% | +34 | PriceUpdateManager | portfolio | Medium |
| 17 | 27.3% | +9 | Simulator | portfolio.history | Medium |
| 18 | 28.0% | +158 | IBWrapper | root | High - needs IB paper |
| 19 | 30.4% | +81 | HistoryManager | portfolio.history | High |
| 20 | 33.1% | +53 | ReportDataCollector | portfolio.report | Medium |
| 21 | 34.3% | +47 | DSChart | portfolio.history | Medium - charting |
| 22 | 34.9% | +59 | OrderStatusController | portfolio.orders | Medium |
| 23 | 38.8% | +91 | Portfolio | portfolio.model | Medium - core model |
| 24 | 48.6% | +7 | OrderExecutor | portfolio.orders | Low |
| 25 | 50.0% | +1 | ConfigurationException | portfolio.exceptions | Low |
| 26 | 52.6% | +7 | RunReport | root | Low |
| 27 | 54.3% | +11 | EasyQuitterStrategy | portfolio.orders | Medium |
| 28 | 56.9% | +21 | AccountManager | portfolio | Medium |
| 29 | 57.1% | +2 | OrderUpdate | portfolio.model | Low |
| 30 | 60.5% | +14 | StockInfo | portfolio.model | Medium |
| 31 | 61.8% | +9 | PortfolioUtils | portfolio.utils | Low |
| 32 | 63.7% | +7 | HolidayManager | portfolio.utils | Low |
| 33 | 63.8% | +3 | PortfolioConfig | portfolio.model | Low |
| 34 | 64.4% | +5 | RunState | portfolio.model | Low |
| 35 | 65.8% | +2 | PortfolioManager | portfolio | Low |
| 36 | 66.7% | +2 | PortfolioHistory | portfolio.history | Low |
| 37 | 67.3% | +7 | AllocationBandChartGenerator | portfolio.report | Low |

## Quick Wins (Near 70%)

These classes need only a few more lines to reach 70%:

1. **ConfigurationException** (50%) - +1 line
2. **OrderUpdate** (57.1%) - +2 lines
3. **PortfolioManager** (65.8%) - +2 lines
4. **PortfolioHistory** (66.7%) - +2 lines
5. **PortfolioConfig** (63.8%) - +3 lines
6. **RunState** (64.4%) - +5 lines
7. **OrderExecutor** (48.6%) - +7 lines
8. **AllocationBandChartGenerator** (67.3%) - +7 lines
9. **HolidayManager** (63.7%) - +7 lines
10. **RunReport** (52.6%) - +7 lines

## Commands

```bash
# Run tests with coverage
mvn clean test -Dtest="com.dotstar.dstrader.standalone.*,com.dotstar.dstrader.standalone.report.*" jacoco:report

# View coverage report
open target/site/jacoco/index.html

# Run specific test
mvn test -Dtest="TestClassName#methodName"
```

## Log

| Date | Action | Coverage Before | Coverage After |
|------|--------|-----------------|----------------|
| 2026-01-18 | Initial setup | 42% at 70%+ | - |
| 2026-01-18 | Added TestExceptions.java (11 exception classes) | - | 19 exceptions at 100% |
| 2026-01-18 | Fixed TestHtmlEmailBuilder.java | 0% → 71.5% | HtmlEmailBuilder OK |
| 2026-01-19 | Added TestSmallClasses.java (4 classes) | 48.8% | 56.0% |
| 2026-01-19 | Added TestJsonAdapters.java | - | Both adapters at 100% |
| 2026-01-19 | Added TestPortfolioHistoryAndManager.java | - | PortfolioHistory tests |
