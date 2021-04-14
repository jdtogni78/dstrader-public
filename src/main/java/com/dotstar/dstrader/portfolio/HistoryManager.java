package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import com.ib.client.Bar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class HistoryManager {
    private Portfolio portfolio;
    private final Map<Integer, Boolean> completed = new HashMap<>();
    private boolean historyUpdated = false;

    public HistoryManager(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void simulateRebalancePeriod(int periods) {
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays((periods + 1) * portfolio.getRebalancePeriod());
        portfolio.setLastRebalance(PortfolioUtils.dateTimeFormatter.format(start));
        portfolio.getAdjustmentManager().calculateNextUpdate();
    }

    public void updateHistory(LocalDateTime when) {
        historyUpdated = false;
        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> {requestHistory(when);});
    }

    public void requestHistory(LocalDateTime when) {
        String queryTime = PortfolioUtils.dateTimeFormatter.format(when);
        portfolio.getStocks().forEach(stockInfo -> {
            completed.put(stockInfo.getId(), false);
            System.out.println(stockInfo.getId() + " " + stockInfo.getSymbol());
            SimpleWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                    "1 D", "1 hour", "MIDPOINT", 1, 1,
                    false, null);

        });
    }

    public void historicalData(int reqId, Bar bar) {
        portfolio.getStocks().forEach(stockInfo -> {
            if (stockInfo.getId() == reqId) {
                System.out.println("historicalData reqId = " + reqId + ", bar = " + bar.time() + " " + bar.close());
                stockInfo.setPrice(bar.close());
                completed.put(stockInfo.getId(), true);
            }
        });
    }

    public void historicalDataEnd(int reqId, String startDateStr, String endDateStr) {
        if (!completed.get(reqId)) {
            System.out.println("DID NOT RECEIVE EXPECTED DATA for " + reqId);
        } else {
            completed.remove(reqId);
        }
        if (completed.isEmpty()) {
            historyUpdated = true;
        }
        System.out.println("historicalDataEnd reqId = " + reqId + ", startDateStr = " + startDateStr + ", endDateStr = " + endDateStr);
    }

    public void historicalDataUpdate(int reqId, Bar bar) {
        System.out.println("historicalDataUpdate reqId = " + reqId + ", bar = " + bar);
    }

    public boolean isHistoryUpdated() {
        return historyUpdated;
    }
}