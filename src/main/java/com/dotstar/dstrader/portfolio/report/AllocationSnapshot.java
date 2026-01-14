package com.dotstar.dstrader.portfolio.report;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * Captures allocation data for a single point in time.
 * Stored in RunState for historical tracking.
 */
@Data
@Builder
public class AllocationSnapshot {
    private String date;  // yyyy-MM-dd format
    private Map<String, StockSnapshot> stocks;

    @Data
    @Builder
    public static class StockSnapshot {
        private String symbol;
        private double currentShare;
        private double targetShare;
        private double minShare;
        private double maxShare;
        private double marketValue;
    }
}
