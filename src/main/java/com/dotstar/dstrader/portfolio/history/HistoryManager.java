package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.*;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Bar;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.log4j.Level;
import org.apache.log4j.Logger;

import static java.time.temporal.ChronoUnit.DAYS;

public class HistoryManager {
    static Logger log = Logger.getLogger("HistoryManager");

    private PortfolioManager portfolioManager;
    private PortfolioHistory history = new PortfolioHistory();
    private PortfolioHistory changeHistory = new PortfolioHistory();
    private final Map<Integer, Boolean> completed = new HashMap<>();
    private final Map<LocalDate, Map<String, Double>> priceCache = new HashMap<>();
    private boolean historyUpdated = false;
//    String historyType = "MIDPOINT";
    String historyType = "TRADES";

    public HistoryManager(PortfolioManager portfolioManager) {
        this.portfolioManager = portfolioManager;
//        log.setLevel(Level.DEBUG);
    }

    public void setHistoryType(String historyType) {
        this.historyType = historyType;
    }

    public void simulatePeriod(LocalDate start, LocalDate end) throws Exception {
        int days = (int) DAYS.between(start, end);
        simulate(start, days);
    }

    public void simulateRebalancePeriod(LocalDate start, int periods) throws Exception {
        Portfolio portfolio = portfolioManager.getPortfolio();
        int days = portfolio.getRebalancePeriod()*periods;
        simulate(start, days);
    }

    private void simulate(LocalDate start, int days) throws Exception {
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolioManager.startSimulation();
        portfolio.setProcessingDate(start);
        portfolio.setLastRebalance((String) null);

        fetchHistory(start, days);

        history.clear();
        changeHistory.clear();
        for (int day = 0; day < days; day++) {
            LocalDate today = start.plusDays(day);
            portfolio.setProcessingDate(today);
            log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateFormatter.format(today));

            portfolio.resetPrices();
            if (setHistoricalData(today)) {
                portfolio.updateTotalMarketValue();
                history.put(today, portfolio);
                portfolio.printBasics(Level.DEBUG);
                AdjustmentManager am = portfolioManager.getAdjustmentManager();
                am.run();
                if (am.getOrdersPlacedCount() > 0) {
                    changeHistory.put(today, portfolio);
                }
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

    public void fetchHistory(LocalDate start, int days) throws Exception {
        log.info("fetchHistory(" + start + ", "+ days +")");
        if (!SimpleWrapper.mainClient().isConnected()) {
            throw new Exception("Client is not connected");
        }
        int d=days;
        while (d > 365) {
            d -= 365;
            int finalD1 = d;
            LocalDate finalStart = start;
            historyUpdated = false;
            PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestPriceHistory(finalStart, 365));
            start = start.plusDays(365);
        }
        int finalD = d;
        LocalDate finalStart1 = start;
        historyUpdated = false;
        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestPriceHistory(finalStart1, finalD));
    }

    private void requestPriceHistory(LocalDate start, int days) {
//        String queryTime = PortfolioUtils.dateTimeFormatter.format(start);
        String queryTime = PortfolioUtils.dateFormatter.format(start.plusDays(days)) + " 16:00:00";
        String stocks = portfolioManager.getPortfolio().getStocks().stream().map(StockInfo::getSymbol).collect(Collectors.joining());
        log.info("requestPriceHistory (" + queryTime + ", " + days + ", " + historyType + ") - " + stocks);

        portfolioManager.getPortfolio().getStocks().forEach(stockInfo -> {
//            stockInfo.nextId();
            completed.put(stockInfo.getId(), false);
            log.info("requestHistory " + stockInfo.getId() + " " + stockInfo.getSymbol() + " " + queryTime + " " + days);
            SimpleWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                    days+" D", "1 day", historyType, 1, 1,
                    false, null);
        });
    }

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
            completed.forEach((rId, complete) -> log.error("req = " + rId + " " +
                    portfolioManager.getPortfolio().getStockInfoById(rId).getSymbol() + " complete " + complete));
            log.error("** historicalDataEnd FAILED");
        } else {
            completed.remove(reqId);
            log.info("** historicalDataEnd reqId = " + reqId + ", startDateStr = " + startDateStr + ", endDateStr = " + endDateStr);
        }
        if (completed.isEmpty()) {
            historyUpdated = true;
            log.info("** historicalDataEnd complete");
        } else {
            log.debug("** historicalDataEnd still have open reqs");
            completed.forEach((rId, complete) -> log.debug("req = " + rId + " " +
                    portfolioManager.getPortfolio().getStockInfoById(rId).getSymbol() + " complete " + complete));
        }
    }

    public synchronized void historicalDataUpdate(int reqId, Bar bar) {
        log.warn("historicalDataUpdate reqId = " + reqId + ", bar = " + bar);
    }

    public void findEarliestTrade() {
        PortfolioUtils.waitAndRetry(this::hasHeadTimestamps, () -> {
            try {
                reqHeadTimestamps();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private boolean hasHeadTimestamps() {
        boolean hasTimestamps = true;
        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
            hasTimestamps = hasTimestamps && (stockInfo.getHeadTimestamp() != null);
        }
        return hasTimestamps;
    }

    private void reqHeadTimestamps() throws Exception {
        SimpleWrapper.validateConnection();
        portfolioManager.getPortfolio().getStocks().forEach(stockInfo -> {
            SimpleWrapper.mainClient().reqHeadTimestamp(stockInfo.getId(), stockInfo.getContract(), "TRADES", 1, 1);
        });
    }

    public void headTimestamp(int reqId, String headTimestamp) {
        StockInfo stockInfo = portfolioManager.getPortfolio().getStockInfoById(reqId);
        log.debug("headTimestamp " + reqId + " " + stockInfo.getSymbol() + " " + headTimestamp);
        stockInfo.setHeadTimestamp(headTimestamp);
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

    public PortfolioHistory getChanges() {
        return changeHistory;
    }

}