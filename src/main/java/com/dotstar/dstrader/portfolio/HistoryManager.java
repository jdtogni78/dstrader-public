package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import com.ib.client.Bar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

public class HistoryManager {
    private Portfolio portfolio;
    private final Map<Integer, Boolean> completed = new HashMap<>();
    private boolean historyUpdated = false;

    public HistoryManager(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void simulateRebalancePeriod(LocalDate start, int periods) throws Exception {
        portfolio.setLastRebalance(PortfolioUtils.dateFormatter.format(start));
        portfolio.getAdjustmentManager().calculateNextUpdate();
        int days = portfolio.getRebalancePeriod()*periods;

        for (int day = 0; day < days; day++) {
            LocalDate today = start.plusDays(day);
            portfolio.setProcessingDate(today);
            System.out.println("*** SIM DAY " + day + " " + PortfolioUtils.dateFormatter.format(today));

            portfolio.resetPrices();
            updateHistory(today);

            AdjustmentManager am = portfolio.getAdjustmentManager();
            am.run();
        }
    }

    public void updateHistory(String when) {
        historyUpdated = false;
        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> {requestHistory(when);});
    }

    public void updateHistory(LocalDate when) {
        String queryTime = PortfolioUtils.dateFormatter.format(when) + " 16:00:00";
        updateHistory(queryTime);
    }

    public void updateHistory(LocalDateTime when) {
        String queryTime = PortfolioUtils.dateTimeFormatter.format(when);
        updateHistory(queryTime);
    }

    public void requestHistory(String queryTime) {
        portfolio.getStocks().forEach(stockInfo -> {
            completed.put(stockInfo.getId(), false);
            System.out.println(stockInfo.getId() + " " + stockInfo.getSymbol());
            SimpleWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                    "1 D", "1 hour", "MIDPOINT", 1, 1,
                    false, null);

        });
    }

    public void historicalData(int reqId, Bar bar) {
        StockInfo stockInfo = portfolio.getStocksInfoById(reqId);
        if (stockInfo != null) {
            System.out.println("historicalData reqId = " + reqId + ", bar = " + bar.time() + " " + bar.close());
            stockInfo.setPrice(bar.close());
            completed.put(stockInfo.getId(), true);
        }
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