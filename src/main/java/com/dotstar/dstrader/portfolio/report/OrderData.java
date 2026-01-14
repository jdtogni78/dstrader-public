package com.dotstar.dstrader.portfolio.report;

import lombok.Builder;
import lombok.Data;

/**
 * Data model for order reporting.
 * Represents a trading order with its current status.
 */
@Data
@Builder
public class OrderData {
    private String symbol;
    private String action;          // BUY, SELL
    private String orderType;       // MKT, LMT, etc.
    private double quantity;
    private double estimatedPrice;
    private double estimatedCost;
    private String status;          // PLANNED, EXECUTED, FAILED, CANCELLED

    /**
     * Check if this is a buy order.
     */
    public boolean isBuy() {
        return "BUY".equalsIgnoreCase(action);
    }

    /**
     * Check if this is a sell order.
     */
    public boolean isSell() {
        return "SELL".equalsIgnoreCase(action);
    }

    /**
     * Check if order was executed successfully.
     */
    public boolean isExecuted() {
        return "EXECUTED".equalsIgnoreCase(status);
    }

    /**
     * Check if order failed.
     */
    public boolean isFailed() {
        return "FAILED".equalsIgnoreCase(status);
    }

    /**
     * Get signed cost (negative for buys, positive for sells).
     */
    public double getSignedCost() {
        return isSell() ? estimatedCost : -estimatedCost;
    }
}
