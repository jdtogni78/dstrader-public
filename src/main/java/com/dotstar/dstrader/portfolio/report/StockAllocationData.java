package com.dotstar.dstrader.portfolio.report;

import lombok.Builder;
import lombok.Data;

/**
 * Data model for stock allocation reporting.
 * Contains current allocation percentage and trading band thresholds.
 */
@Data
@Builder
public class StockAllocationData {
    private String symbol;
    private double currentShare;      // Current % of portfolio (0.0 to 1.0)
    private double targetShare;       // Target % (0.0 to 1.0)
    private double minShare;          // Lower band: targetShare - deviationTrigger
    private double maxShare;          // Upper band: targetShare + deviationTrigger
    private double marketValue;       // Current market value in dollars
    private double price;             // Current price per share
    private double position;          // Number of shares held
    private boolean needsRebalance;   // True if outside trading band

    /**
     * Check if current allocation is below the minimum threshold.
     */
    public boolean isBelowMin() {
        return currentShare < minShare;
    }

    /**
     * Check if current allocation is above the maximum threshold.
     */
    public boolean isAboveMax() {
        return currentShare > maxShare;
    }

    /**
     * Check if current allocation is within the valid trading band.
     */
    public boolean isWithinBand() {
        return !isBelowMin() && !isAboveMax();
    }

    /**
     * Calculate deviation from target as a percentage.
     * Positive means over-allocated, negative means under-allocated.
     */
    public double getDeviationFromTarget() {
        return currentShare - targetShare;
    }

    /**
     * Get the band width (deviation trigger).
     */
    public double getBandWidth() {
        return (maxShare - minShare) / 2.0;
    }
}
