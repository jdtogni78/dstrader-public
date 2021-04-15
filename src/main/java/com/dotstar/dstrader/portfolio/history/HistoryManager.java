package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.AdjustmentManager;
import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import com.ib.client.Bar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.apache.log4j.Logger;

public class HistoryManager {
    static Logger log = Logger.getLogger("HistoryManager");

    private Portfolio portfolio;
    private PortfolioHistory history = new PortfolioHistory();
    private final Map<Integer, Boolean> completed = new HashMap<>();
    private boolean historyUpdated = false;

    public HistoryManager(Portfolio portfolio) {
        this.portfolio = portfolio;
//        log.setLevel(Level.DEBUG);
    }

    public void simulateRebalancePeriod(LocalDate start, int periods) throws Exception {
        history.clear();
        portfolio.setLastRebalance(PortfolioUtils.dateFormatter.format(start));
        int days = portfolio.getRebalancePeriod()*periods;

        for (int day = 0; day < days; day++) {
            LocalDate today = start.plusDays(day);
            portfolio.setProcessingDate(today);
            log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateFormatter.format(today));

            portfolio.resetPrices();
            if (updateHistory(today)) {
                portfolio.updateTotalMarketValue();
                history.put(today, (Portfolio) portfolio.clone());
                portfolio.printBasics();
                AdjustmentManager am = portfolio.getAdjustmentManager();
                am.run();
            } else {
                log.error("Could not update historical data, will skip today");
            }
        }
    }

    public boolean updateHistory(String when) {
        historyUpdated = false;
        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> {requestHistory(when);});
        return historyUpdated;
    }

    public boolean updateHistory(LocalDate when) {
        String queryTime = PortfolioUtils.dateFormatter.format(when) + " 16:00:00";
        return updateHistory(queryTime);
    }

    public boolean updateHistory(LocalDateTime when) {
        String queryTime = PortfolioUtils.dateTimeFormatter.format(when);
        return updateHistory(queryTime);
    }

    public void requestHistory(String queryTime) {
        portfolio.getStocks().forEach(stockInfo -> {
            completed.put(stockInfo.getId(), false);
            log.debug("requestHistory " + stockInfo.getId() + " " + stockInfo.getSymbol());
            SimpleWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                    "1 D", "8 hours", "MIDPOINT", 1, 1,
                    false, null);

        });
    }

    public synchronized void historicalData(int reqId, Bar bar) {
        StockInfo stockInfo = portfolio.getStockInfoById(reqId);
        if (stockInfo != null) {
            log.debug("** historicalData reqId = " + reqId + ", symbol = " + stockInfo.getSymbol() +
                    ", bar = " + bar.time() + " " + bar.close());
            stockInfo.setPrice(bar.close());
            completed.put(stockInfo.getId(), true);
        }
    }

    public synchronized void historicalDataEnd(int reqId, String startDateStr, String endDateStr) {
        if (!completed.get(reqId)) {
            log.warn("DID NOT RECEIVE EXPECTED DATA for " + reqId);
        } else {
            completed.remove(reqId);
            log.debug("** historicalDataEnd reqId = " + reqId + ", startDateStr = " + startDateStr + ", endDateStr = " + endDateStr);
        }
        if (completed.isEmpty()) {
            historyUpdated = true;
            log.debug("** historicalDataEnd complete");
        }
    }

    public synchronized void historicalDataUpdate(int reqId, Bar bar) {
        log.warn("historicalDataUpdate reqId = " + reqId + ", bar = " + bar);
    }

    public synchronized boolean isHistoryUpdated() {
        return historyUpdated;
    }

    public PortfolioHistory getHistory() {
        return history;
    }

}