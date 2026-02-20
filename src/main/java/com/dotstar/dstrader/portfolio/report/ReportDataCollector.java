package com.dotstar.dstrader.portfolio.report;

import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Collects and structures all data needed for portfolio reports.
 * This is the single source of truth for email report generation.
 */
@Getter
public class ReportDataCollector {
    @Setter private String portfolioName;
    @Setter private String accountName;
    @Setter private String nickName;
    private LocalDateTime processingTime;

    private List<StockAllocationData> stockAllocations = new ArrayList<>();
    private List<String> errors = new ArrayList<>();
    private List<String> warnings = new ArrayList<>();
    private List<String> infoMessages = new ArrayList<>();
    private List<OrderData> plannedOrders = new ArrayList<>();
    private List<OrderData> executedOrders = new ArrayList<>();

    @Setter private RunState.Phase finalPhase;
    @Setter private double totalMarketValue;
    @Setter private double cashValue;
    @Setter private double cashAvailable;
    @Setter private double cashCurrentShare;
    @Setter private double cashTargetShare;
    @Setter private String logFilePath;

    // Status flags from portfolio
    @Setter private boolean neededUpdate;
    private boolean isDueByDate;
    private boolean wasRebalancedRecently;
    private boolean wasTooDistant;
    @Setter private long daysSinceRebalance;
    private List<String> reasons = new ArrayList<>();

    // Previous run values for comparison
    @Setter private Double previousTotalMarketValue;
    @Setter private Double previousCashValue;
    @Setter private String previousRunDate;

    public ReportDataCollector() {
        this.processingTime = LocalDateTime.now();
    }

    /**
     * Extract all relevant data from a portfolio for reporting.
     */
    public void collectFromPortfolio(Portfolio portfolio) {
        if (portfolio == null) return;

        this.portfolioName = portfolio.getName();
        this.accountName = portfolio.getAccountName();
        this.nickName = portfolio.getNickName();
        this.totalMarketValue = portfolio.getTotalMarketValue();
        this.cashValue = portfolio.getCashValue();
        this.cashAvailable = portfolio.getCashAvailableForTrades();
        this.cashCurrentShare = portfolio.getCashCurrentShare();
        this.cashTargetShare = portfolio.getCashTarget();

        // Status flags
        this.neededUpdate = portfolio.neededUpdate();
        this.isDueByDate = portfolio.getRunState() != null && portfolio.getRunState().isDueByDate();
        this.wasRebalancedRecently = portfolio.isWasRebalancedRecently();
        this.wasTooDistant = portfolio.isWasTooDistant();
        this.daysSinceRebalance = portfolio.getDaysSinceRebalance();

        // Collect stock allocations
        stockAllocations.clear();
        for (StockInfo stock : portfolio.getStocks()) {
            stockAllocations.add(extractAllocationData(stock, portfolio.getTotalMarketValue()));
        }

        // Add cash as a pseudo-allocation for completeness
        stockAllocations.add(StockAllocationData.builder()
                .symbol("CASH")
                .currentShare(cashCurrentShare)
                .targetShare(cashTargetShare)
                .minShare(Math.max(0, cashTargetShare - 0.05))
                .maxShare(cashTargetShare + 0.05)
                .marketValue(cashValue)
                .price(1.0)
                .position(cashValue)
                .needsRebalance(false)
                .build());
    }

    /**
     * Extract allocation data from a StockInfo.
     */
    private StockAllocationData extractAllocationData(StockInfo stock, double totalMarketValue) {
        double currentShare = 0.0;
        try {
            currentShare = stock.getCurrentShare();
        } catch (NoPortfolioException e) {
            // If no portfolio, calculate manually
            if (totalMarketValue > 0) {
                currentShare = stock.getMarketValue() / totalMarketValue;
            }
        }

        double targetShare = stock.getTargetShare();
        double deviation = stock.getDeviationTrigger();

        // Stocks with zero target allocation are "tracking only" - never flag as out of band
        boolean needsRebalance = false;
        if (targetShare > 0) {
            try {
                needsRebalance = stock.needsRebalance();
            } catch (Exception e) {
                // Calculate manually if method fails
                needsRebalance = currentShare < (targetShare - deviation) ||
                               currentShare > (targetShare + deviation);
            }
        }

        return StockAllocationData.builder()
                .symbol(stock.getSymbol())
                .currentShare(currentShare)
                .targetShare(targetShare)
                .minShare(targetShare - deviation)
                .maxShare(targetShare + deviation)
                .marketValue(stock.getMarketValue())
                .price(stock.getPrice())
                .position(stock.getPosition())
                .needsRebalance(needsRebalance)
                .build();
    }

    /**
     * Collect order data from a trading plan.
     */
    public void collectFromPlan(Plan plan) {
        if (plan == null) return;

        plannedOrders.clear();
        for (StockOrder stockOrder : plan.getOrders()) {
            plannedOrders.add(OrderData.builder()
                    .symbol(stockOrder.stockInfo.getSymbol())
                    .action(stockOrder.order != null ?
                            stockOrder.order.action().toString() : "UNKNOWN")
                    .orderType(stockOrder.order != null ?
                            stockOrder.order.orderType().toString() : "MKT")
                    .quantity(stockOrder.getQuantity())
                    .estimatedPrice(stockOrder.stockInfo.getPrice())
                    .estimatedCost(stockOrder.getCost())
                    .status("PLANNED")
                    .build());
        }
    }

    /**
     * Mark an order as executed.
     */
    public void markOrderExecuted(String symbol, String status) {
        for (OrderData order : plannedOrders) {
            if (order.getSymbol().equals(symbol)) {
                order.setStatus(status);
                executedOrders.add(order);
                break;
            }
        }
    }

    // Error/Warning collection methods
    public void addError(String message) {
        errors.add(message);
    }

    public void addWarning(String message) {
        warnings.add(message);
    }

    public void addInfo(String message) {
        infoMessages.add(message);
    }

    public void addReason(String reason) {
        reasons.add(reason);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public boolean hasWarnings() {
        return !warnings.isEmpty();
    }

    public int getErrorCount() {
        return errors.size();
    }

    public int getWarningCount() {
        return warnings.size();
    }

    /**
     * Get all stocks that need rebalancing.
     */
    public List<StockAllocationData> getStocksNeedingRebalance() {
        return stockAllocations.stream()
                .filter(StockAllocationData::isNeedsRebalance)
                .toList();
    }

    /**
     * Get all stocks that are out of their trading band.
     */
    public List<StockAllocationData> getStocksOutOfBand() {
        return stockAllocations.stream()
                .filter(s -> !s.isWithinBand())
                .toList();
    }

    /**
     * Get status summary for email subject.
     */
    public String getStatusSummary() {
        if (hasErrors()) {
            return "FAILED";
        } else if (hasWarnings()) {
            return "WARNING";
        } else if (neededUpdate) {
            return "REBALANCED";
        } else {
            return "OK";
        }
    }

    /**
     * Get display name for the account (nickname if available, otherwise accountName).
     */
    public String getDisplayName() {
        if (nickName != null && !nickName.isBlank()) {
            return nickName;
        }
        return accountName != null ? accountName : "Unknown";
    }

    /**
     * Get immutable copy of errors.
     */
    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    /**
     * Get immutable copy of warnings.
     */
    public List<String> getWarnings() {
        return Collections.unmodifiableList(warnings);
    }

    /**
     * Clear all collected data (for reuse).
     */
    public void clear() {
        stockAllocations.clear();
        errors.clear();
        warnings.clear();
        infoMessages.clear();
        plannedOrders.clear();
        executedOrders.clear();
        reasons.clear();
    }

    /**
     * Load previous values from allocation history for comparison.
     */
    public void loadPreviousFromHistory(List<AllocationSnapshot> history) {
        if (history == null || history.isEmpty()) return;

        // Sort by date descending and get the most recent that's not today
        String today = java.time.LocalDate.now().format(
                java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"));

        AllocationSnapshot previous = history.stream()
                .filter(s -> !s.getDate().equals(today))
                .max((a, b) -> a.getDate().compareTo(b.getDate()))
                .orElse(null);

        if (previous != null) {
            this.previousRunDate = previous.getDate();

            // Calculate previous total market value from stocks
            double prevTotal = previous.getStocks().values().stream()
                    .mapToDouble(AllocationSnapshot.StockSnapshot::getMarketValue)
                    .sum();
            if (prevTotal > 0) {
                this.previousTotalMarketValue = prevTotal;
            }
        }
    }

    /**
     * Get total market value change from previous run.
     */
    public Double getMarketValueChange() {
        if (previousTotalMarketValue == null || previousTotalMarketValue == 0) return null;
        return totalMarketValue - previousTotalMarketValue;
    }

    /**
     * Get total market value change percentage from previous run.
     */
    public Double getMarketValueChangePercent() {
        if (previousTotalMarketValue == null || previousTotalMarketValue == 0) return null;
        return (totalMarketValue - previousTotalMarketValue) / previousTotalMarketValue;
    }

    /**
     * Check if we have previous run data for comparison.
     */
    public boolean hasPreviousData() {
        return previousTotalMarketValue != null && previousTotalMarketValue > 0;
    }
}
