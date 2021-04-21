package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.*;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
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

    private final PortfolioManager portfolioManager;
    private final PortfolioHistory history = new PortfolioHistory();
    private final PortfolioHistory changeHistory = new PortfolioHistory();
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
            if (setHistoricalData(today) && isMarketOpen(today)) {
                portfolio.updateTotalMarketValue();
                history.put(today, portfolio, "before");
                portfolio.printBasics(Level.DEBUG);
                SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();

                if (portfolio.needsRebalance()) {
                    changeHistory.put(today, portfolio, "before");
                }
                am.runStrategy();
                if (am.getOrdersPlacedCount() > 0) {
                    changeHistory.put(today, portfolio, null);
                }
            } else {
                log.error("Could not update historical data, will skip today");
            }
        }
    }

    private boolean isMarketOpen(LocalDate today) {
        // TODO Implement and test market calendar
        return true;
    }

    private boolean setHistoricalData(LocalDate today) throws Exception {
        Map<String, Double> prices = priceCache.get(today);
        if (prices != null) {
            for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
                String symbol = stockInfo.getSymbol();
                Double price = prices.get(symbol);

                // Some funds are calculated w delay, furthermore
                // we can accept move on with slightly old data for now
                // TODO allow different leneancy per symbol
                int noPriceFor = 0;
                while ((price == null || price == 0) && noPriceFor < 3) {
                    noPriceFor++;
                    prices = priceCache.get(today.minusDays(noPriceFor));
                    if (prices != null) {
                        price = prices.get(symbol);
                    }
                }
                if (price == null || price == 0) {
                    throw new Exception("Missing price for " + symbol + " at " + today);
                } else {
                    stockInfo.setPrice(price);
                }
            }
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
        LocalDate tmpDate = start;
        while (d > 365) {
            d -= 365;
            LocalDate finalStart = tmpDate;
            historyUpdated = false;
            PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestPriceHistory(finalStart, 365));
            validatePrices(start, days);
            tmpDate = tmpDate.plusDays(365);
        }
        int finalD = d;
        LocalDate finalStart1 = start;
        historyUpdated = false;
        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestPriceHistory(finalStart1, finalD));

        validatePrices(start, days);
    }

    private void validatePrices(LocalDate start, int days) throws Exception {
        int errors = 0;

        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
            String symbol = stockInfo.getSymbol();

            int noPriceFor = 0;
            LocalDate date = null;
            LocalDate foundDate = null;
            for (Map.Entry<LocalDate, Map<String, Double>> entry : priceCache.entrySet()) {
                date = entry.getKey();

                Map<String, Double> prices = entry.getValue();

                if (!date.isBefore(start)) {
                    Double price = prices.get(symbol);

                    if (price == null || price == 0) {
                        noPriceFor++;
                    } else {
                        foundDate = date;
                        // TODO test noPriceFor
                        if (noPriceFor > 3) {
                            log.error(symbol + " does not have price for " + noPriceFor + " days by " + date.format(PortfolioUtils.dateDashFormatter));
                            errors++;
                        }
                        noPriceFor = 0;
                    }
                }
            }
            // TODO test noPriceFor
            if (noPriceFor > 3) {
                if (foundDate == null) {
                    foundDate = date;
                }

                log.error(symbol + " does not have price for " + noPriceFor + " days by " + foundDate.format(PortfolioUtils.dateDashFormatter));
                errors++;
            }
        }
        if (errors > 0) { // TODO create testcase w mockito
            throw new Exception("Could not find prices");
        }
    }

    private void requestPriceHistory(LocalDate start, int days) {
//        String queryTime = PortfolioUtils.dateTimeFormatter.format(start);
        String stocks = portfolioManager.getPortfolio().getStocks().stream().map(StockInfo::getSymbol).collect(Collectors.joining(","));
        log.info("requestPriceHistory (" + start.format(PortfolioUtils.dateDashFormatter) + ", " + days + ", " + historyType + ") - " + stocks);

        portfolioManager.getPortfolio().getStocks().forEach(stockInfo -> {
//            stockInfo.nextId();
            LocalDate tmpDate = start;
            String queryTime = PortfolioUtils.dateFormatter.format(tmpDate.plusDays(days)) + " 16:00:00";
            completed.put(stockInfo.getId(), false);
            // TODO Improve handling of reqIds, multiple
            log.info("requestHistory " + stockInfo.getId() + " " + stockInfo.getSymbol() + " " + queryTime + " " + days);
            SimpleWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                    days + " D", "1 day", historyType, 1, 1,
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
        if (completed.get(reqId)) {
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
            log.debug(stockInfo.getId());
            SimpleWrapper.mainClient().reqHeadTimestamp(stockInfo.getId(), stockInfo.getContract(),
                    "TRADES", 1, 1);
        });
    }

    public synchronized void headTimestamp(int reqId, String headTimestamp) {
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

    public synchronized Map<LocalDate, Map<String, Double>> getPriceCache() {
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