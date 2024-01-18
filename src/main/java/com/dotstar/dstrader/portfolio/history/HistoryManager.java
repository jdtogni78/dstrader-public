package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.BaseStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Bar;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static java.time.temporal.ChronoUnit.DAYS;

public class HistoryManager {
    private static final Logger log = LogManager.getLogger("HistoryManager");

    private final PortfolioManager portfolioManager;
    private final PortfolioHistory history = new PortfolioHistory();
    private final PortfolioHistory changeHistory = new PortfolioHistory();
    private final Map<Integer, Boolean> completed = new HashMap<>();
    private final PriceCache priceCache = PriceCache.mainCache();

    private boolean historyUpdated = false;
//    private String historyType = "MIDPOINT";
    private String historyType = "TRADES";
//    private String historyType = "ADJUSTED_LAST";
    private int timeout = 2*1000;
    private int retries = 7;
    private final IBWrapper ibWrapper;

    public HistoryManager(PortfolioManager portfolioManager) {
        this.portfolioManager = portfolioManager;
        this.ibWrapper = portfolioManager.getIBWrapper();
//        log.setLevel(Level.DEBUG);
    }

    public void setTimeout(int timeout) {
        this.timeout = timeout;
    }

    public void setRetries(int retries) {
        this.retries = retries;
    }

    public void setHistoryType(String historyType) {
        this.historyType = historyType;
    }

    public void simulatePeriod(LocalDateTime start, LocalDate end) throws RunnableException, NoPriceException,
            InvalidOrderQuantityException, OrderIdException, MarketIsClosedException, UnsupportedOrderActionException,
            HasOpenOrderException, InsufficientCashException, InvalidOrderSizeException, NoPortfolioException,
            InvalidOrderTypeException {
        int days = (int) DAYS.between(start.toLocalDate(), end);
        simulate(start, days);
    }

    public void simulateRebalancePeriod(LocalDateTime start, int periods) throws RunnableException, NoPriceException,
            InvalidOrderQuantityException, OrderIdException, MarketIsClosedException, UnsupportedOrderActionException,
            HasOpenOrderException, InsufficientCashException, InvalidOrderSizeException, NoPortfolioException,
            InvalidOrderTypeException, CannotCreateStockInfo {
        Portfolio portfolio = portfolioManager.getPortfolio();
        int days = portfolio.getRunState().getRebalancePeriod()*periods;
        simulate(start, days);
    }

    private void simulate(LocalDateTime start, int days) throws RunnableException, NoPriceException,
            MarketIsClosedException, InvalidOrderQuantityException, OrderIdException, HasOpenOrderException,
            UnsupportedOrderActionException, InsufficientCashException, InvalidOrderSizeException, NoPortfolioException, InvalidOrderTypeException, CannotCreateStockInfo {

        BaseStrategy am = portfolioManager.getStrategy();
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolioManager.startSimulation(priceCache, am.getOrderStatusController());
        portfolio.getRunState().setProcessingDateTime(start);
        portfolio.getRunState().setLastRebalance((String) null);

        fetchHistory(start, days);

        history.clear();
        changeHistory.clear();
        LocalDateTime lastDay = null;
        for (int day = 0; day < days; day++) {
            LocalDateTime today = start.plusDays(day);
            portfolio.getRunState().setProcessingDateTime(today);
            log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateNumbersOnlyFormatter.format(today));

            if (today.getDayOfMonth() == 1 && portfolio.getMonthlyDeposit() != 0) {
                portfolio.setCashValue(portfolio.getCashValue() + portfolio.getMonthlyDeposit());
                log.info("Monthly deposit added ($" + portfolio.getMonthlyDeposit() + ")");
            }

            portfolio.printBasics(Level.DEBUG);
            portfolio.resetPrices();
            if (setHistoricalData(today) && isMarketOpen(today)) {
                portfolio.adjustMultipliers();
                portfolio.updateTotalMarketValue();
                history.put(today, portfolio, "before");

                portfolioManager.getSimulator().executePendingOrders(lastDay, today);

                if (portfolio.needsRebalance()) {
                    changeHistory.put(today, portfolio, "before");
                }
                am.runStrategy();
                if (am.getOrdersPlacedCount() > 0) {
                    changeHistory.put(today, portfolio, null);
                }
                lastDay = today;
            } else {
                log.warn("Could not update historical data, will skip today");
            }
            portfolio.setMaxCashLastYear(
                    Math.max(portfolio.getCashTargetValue() + portfolio.getCashReserve(),
                            portfolio.getMaxCashLastYear()));
        }
    }

    public void sendAssetReportPeriod(String fundCode, LocalDateTime start, LocalDate end, String mode) throws RunnableException, NoPriceException, IOException, URISyntaxException {
        int days = (int) DAYS.between(start.toLocalDate(), end);
        sendAssetReport(fundCode, start, days, mode);
    }

    private void sendAssetReport(String fundCode, LocalDateTime start, int days, String mode) throws RunnableException, NoPriceException,
            IOException, URISyntaxException {
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolioManager.startSimulation(priceCache, ibWrapper.getOrderStatusController());
        portfolio.getRunState().setProcessingDateTime(start);
        portfolio.getRunState().setLastRebalance((String) null);

        fetchHistory(start, days);

        history.clear();
        changeHistory.clear();
        for (int day = 0; day < days; day++) {
            LocalDateTime today = start.plusDays(day);
            portfolio.getRunState().setProcessingDateTime(today);
            log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateNumbersOnlyFormatter.format(today));

            portfolio.resetPrices();
            if (setHistoricalData(today, true) && isMarketOpen(today)) {
                portfolio.adjustMultipliers();
                portfolio.updateTotalMarketValue();
                history.put(today, portfolio, "before");
                portfolio.printBasics(Level.DEBUG);
                portfolio.sendAssetReport(fundCode, mode);
            } else {
                log.warn("Could not update historical data, will skip today");
            }
        }
    }

    private boolean isMarketOpen(LocalDateTime today) {
        // TODO Implement and test market calendar
        return true;
    }

    private boolean setHistoricalData(LocalDateTime today) throws NoPriceException {
        return this.setHistoricalData(today, false);
    }

    private boolean setHistoricalData(LocalDateTime today, boolean suppressNoPrices) throws NoPriceException {
        if (priceCache.hasDataFor(today)) {
            for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
                String symbol = stockInfo.getSymbol();
                Double price = priceCache.get(today, symbol);

                // Some funds are calculated w delay, furthermore
                // we can accept move on with slightly old data for now
                // TODO allow different leneancy per symbol
                int noPriceFor = 0;
                while ((price == null || price == 0) && noPriceFor < 3) {
                    noPriceFor++;
                    price = priceCache.get(today.minusDays(noPriceFor), symbol);
                }
                if (price == null || price == 0) {
                    if (!suppressNoPrices) {
                        throw new NoPriceException("Missing price for " + symbol + " at " + today);
                    }
                } else {
                    stockInfo.setPrice(price);
                }
            }
            return true;
        }
        return false;
    }

    public void fetchHistory(LocalDateTime start, int days) throws RunnableException, NoPriceException {
        log.info("fetchHistory(" + start + ", "+ days +")");

        int d=days;
        LocalDateTime tmpDate = start;
        int fetchDays = 365;

        while (d > 0) {
            historyUpdated = false;
            fetchDays = Math.min(fetchDays, d);
            fetchAndValidateHistory(tmpDate, fetchDays);
            tmpDate = tmpDate.plusDays(fetchDays);
            d -= fetchDays;
        }
    }

    private void fetchAndValidateHistory(LocalDateTime finalStart, int days) throws RunnableException {
        PortfolioUtils.waitAndRetry(ibWrapper, () -> (historyUpdated), () -> {
                    try {
                        requestPriceHistory(finalStart, days);
                    } catch (CannotCreateStockInfo e) {
                        e.printStackTrace();
                    }
                },
                timeout, retries);
        validatePrices(finalStart, days);
    }

    private void validatePrices(LocalDateTime start, int days) {
        int errors = 0;

        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
            String symbol = stockInfo.getSymbol();
            errors += priceCache.hasDataFor(symbol, start, days);
        }
        if (errors > 0) { // TODO create testcase w mockito
//            throw new NoPriceException("Could not find prices");
        }
    }

    private void requestPriceHistory(LocalDateTime start, int days) throws ConnectionException, CannotCreateStockInfo {
//        String queryTime = PortfolioUtils.dateTimeFormatter.format(start);
        String stocks = portfolioManager.getPortfolio().getStocks().stream().map(StockInfo::getSymbol).collect(Collectors.joining(","));
        log.info("requestPriceHistory (" + start.format(PortfolioUtils.dateDashFormatter) + ", " + days + ", " + historyType + ") - " + stocks);

        boolean needsFetch = false;
        log.debug("** Stocks: " + portfolioManager.getPortfolio().getStocks()
                .stream().map(StockInfo::getSymbol).collect(Collectors.joining(",")));
        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {//            stockInfo.nextId();
            LocalDateTime tmpDate = start.plusDays(days);
            String queryTime = PortfolioUtils.dateTimeFormatter.format(tmpDate) + " America/Los_Angeles";
            if (!priceCache.hasCachedPrices(stockInfo.getSymbol(), start, tmpDate)) {
                ibWrapper.validateConnection();
                needsFetch = true;
                completed.put(stockInfo.getId(), false);
                // TODO Improve handling of reqIds, multiple
                log.info("requestHistory " + stockInfo.getId() + " " + stockInfo.getSymbol() + " -" + queryTime + "- " +
                        days + " " + historyType);
                ibWrapper.mainClient().cancelHistoricalData(stockInfo.getId()); // stop prev request
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
                ibWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                        days + " D", "1 day", historyType, 1, 1,
                        false, null);
            } else {
                log.info("requestPriceHistory already has data for " + stockInfo.getSymbol() + " " + start + " - " + tmpDate);
            }
        }
        if (!needsFetch) {
            historyUpdated = true;
        }
    }

    public synchronized void historicalData(int reqId, Bar bar) {
        StockInfo stockInfo = portfolioManager.getPortfolio().getStockInfoById(reqId);
        if (stockInfo != null) {
            log.debug("** historicalData reqId = " + reqId + ", symbol = " + stockInfo.getSymbol() +
                    ", bar = `" + bar.time() + "` " + bar.close());

            LocalDateTime date = convertBarTime(bar.time()).atTime(10,0);
            priceCache.put(stockInfo.getSymbol(), date, bar);
            completed.put(reqId, true);
        } else {
            log.error("historicalData cannot find symbol for reqid " + reqId);
            log.debug("** historicalData reqId = " + reqId + ", symbol = ??? " +
                    ", bar = `" + bar.time() + "` " + bar.close());
        }
    }

    public static LocalDate convertBarTime(String time) {
        return LocalDate.parse(time, PortfolioUtils.dateNumbersOnlyFormatter);
    }

    public static LocalDateTime convertHistoricalTime(String dateTime) {
        try {
            return LocalDateTime.parse(dateTime, PortfolioUtils.dateTimeFormatter);
        } catch (Exception e) {
            return LocalDateTime.parse(dateTime, PortfolioUtils.dateTimeFormatterB);
        }
    }

    public synchronized void historicalDataEnd(int reqId, String startDateStr, String endDateStr) {
        log.debug("historicalDataEnd");
        if (completed.get(reqId) == null) {
            log.error("Request id not being processed " + reqId);
            return;
        }
        if (completed.get(reqId)) {
            ibWrapper.mainClient().cancelHistoricalData(reqId);
            completed.remove(reqId);
            log.info("** historicalDataEnd reqId = " + reqId + ", startDateStr = " + startDateStr + ", endDateStr = " + endDateStr);
            // TODO Test here
            priceCache.setCachedPrices(
                    portfolioManager.getPortfolio().getStockInfoById(reqId).getSymbol(),
                    convertHistoricalTime(startDateStr),
                    convertHistoricalTime(endDateStr));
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

    public void findEarliestTrade() throws RunnableException {
        PortfolioUtils.waitAndRetry(ibWrapper, this::hasHeadTimestamps, () -> {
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

    private void reqHeadTimestamps() throws ConnectionException, CannotCreateStockInfo {
        ibWrapper.validateConnection();
        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
            log.debug(stockInfo.getId());
            ibWrapper.mainClient().reqHeadTimestamp(stockInfo.getId(), stockInfo.getContract(),
                    "TRADES", 1, 1);
        }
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

    public String jsonStringPriceCache() {
        return priceCache.jsonStringPriceCache();
    }

    public PortfolioHistory getChanges() {
        return changeHistory;
    }

}