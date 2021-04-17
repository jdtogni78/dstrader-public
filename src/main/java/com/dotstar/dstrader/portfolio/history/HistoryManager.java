package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.*;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Bar;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import org.apache.log4j.Logger;

public class HistoryManager {
    static Logger log = Logger.getLogger("HistoryManager");

    private PortfolioManager portfolioManager;
    private PortfolioHistory history = new PortfolioHistory();
    private final Map<Integer, Boolean> completed = new HashMap<>();
    private final Map<LocalDate, Map<String, Double>> priceCache = new HashMap<>();
    private boolean historyUpdated = false;

    public HistoryManager(PortfolioManager portfolioManager) {
        this.portfolioManager = portfolioManager;
//        log.setLevel(Level.DEBUG);
    }

    public void simulateRebalancePeriod(LocalDate start, int periods) throws Exception {
        history.clear();
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setLastRebalance(start);

        int days = portfolio.getRebalancePeriod()*periods;
        fetchHistory(start, days);

        for (int day = 0; day < days; day++) {
            LocalDate today = start.plusDays(day);
            portfolio.setProcessingDate(today);
            log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateFormatter.format(today));

            portfolio.resetPrices();
            if (setHistoricalData(today)) {
                portfolio.updateTotalMarketValue();
                history.put(today, portfolioManager.getPortfolio());
                portfolio.printBasics();
                AdjustmentManager am = portfolioManager.getAdjustmentManager();
                am.run();
            } else {
                log.error("Could not update historical data, will skip today");
            }
        }
    }

    private boolean setHistoricalData(LocalDate today) {
        Map<String, Double> prices = priceCache.get(today);
        if (prices != null) {
            portfolioManager.getPortfolio().getStocks().forEach(stockInfo -> {
                Double price = prices.get(stockInfo.getSymbol());
                if (price != null) {
                    stockInfo.setPrice(price);
                }
            });
            return true;
        }
        return false;
    }

    public void fetchHistory(LocalDate start, int days) {
        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestHistory(start, days));
    }

    private void requestHistory(LocalDate start, int days) {
//        String queryTime = PortfolioUtils.dateTimeFormatter.format(start);
        String queryTime = PortfolioUtils.dateFormatter.format(start.plusDays(days)) + " 16:00:00";

        portfolioManager.getPortfolio().getStocks().forEach(stockInfo -> {
            completed.put(stockInfo.getId(), false);
            log.debug("requestHistory " + stockInfo.getId() + " " + stockInfo.getSymbol() + " " + queryTime + " " + days);
            SimpleWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                    days+" D", "1 day", "MIDPOINT", 1, 1,
                    false, null);
        });
    }


//    public boolean updateHistory(String when) {
//        historyUpdated = false;
//        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestHistory(when));
//        return historyUpdated;
//    }
//
//    public boolean updateHistory(LocalDate when) {
//        String queryTime = PortfolioUtils.dateFormatter.format(when) + " 16:00:00";
//        return updateHistory(queryTime);
//    }
//
//    public boolean updateHistory(LocalDateTime when) {
//        String queryTime = PortfolioUtils.dateTimeFormatter.format(when);
//        return updateHistory(queryTime);
//    }

    public synchronized void historicalData(int reqId, Bar bar) {
        StockInfo stockInfo = portfolioManager.getPortfolio().getStockInfoById(reqId);
        if (stockInfo != null) {
            log.debug("** historicalData reqId = " + reqId + ", symbol = " + stockInfo.getSymbol() +
                    ", bar = `" + bar.time() + "` " + bar.close());

            LocalDate date = LocalDate.from(PortfolioUtils.dateFormatter.parse(bar.time()));
            Map<String, Double> prices = priceCache.get(date);
            if (prices == null) {
                prices = new HashMap<>();
                priceCache.put(date, prices);
            }
            prices.put(stockInfo.getSymbol(), bar.close());
            completed.put(reqId, true);
        } else {
            log.error("historicalData cannot find symbol for reqid " + reqId);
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
        } else {
            log.debug("** historicalDataEnd FAILED");
            completed.forEach((rId, complete) -> System.out.println("req = " + rId + " complete " + complete));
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

    public Map<LocalDate, Map<String, Double>> getPriceCache() {
        return priceCache;
    }

    public String jsonStringPriceCache() {
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        return gson.toJson(priceCache);
    }
}