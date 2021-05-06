package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.*;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Bar;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import static java.time.temporal.ChronoUnit.DAYS;

public class HistoryManager {
    private static Logger log = LogManager.getLogger("HistoryManager");

    private final PortfolioManager portfolioManager;
    private final PortfolioHistory history = new PortfolioHistory();
    private final PortfolioHistory changeHistory = new PortfolioHistory();
    private final Map<Integer, Boolean> completed = new HashMap<>();
    private final PriceCache priceCache = PriceCache.mainCache();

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

    public void simulatePeriod(LocalDate start, LocalDate end) throws RunnableException, NoPriceException,
            InvalidOrderQuantityException, OrderIdException, MarketIsClosedException, InvalidOrderActionException,
            HasOpenOrderException, InsufficientCashException {
        int days = (int) DAYS.between(start, end);
        simulate(start, days);
    }

    public void simulateRebalancePeriod(LocalDate start, int periods) throws RunnableException, NoPriceException,
            InvalidOrderQuantityException, OrderIdException, MarketIsClosedException, InvalidOrderActionException,
            HasOpenOrderException, InsufficientCashException {
        Portfolio portfolio = portfolioManager.getPortfolio();
        int days = portfolio.getRunState().getRebalancePeriod()*periods;
        simulate(start, days);
    }

    private void simulate(LocalDate start, int days) throws RunnableException, NoPriceException,
            MarketIsClosedException, InvalidOrderQuantityException, OrderIdException, HasOpenOrderException,
            InvalidOrderActionException, InsufficientCashException {
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolioManager.startSimulation();
        portfolio.getRunState().setProcessingDateTime(start.atTime(10,0));
        portfolio.getRunState().setLastRebalance((String) null);

        fetchHistory(start, days);

        history.clear();
        changeHistory.clear();
        for (int day = 0; day < days; day++) {
            LocalDate today = start.plusDays(day);
            portfolio.getRunState().setProcessingDateTime(today.atTime(10,0));
            log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateNumbersOnlyFormatter.format(today));

            if (today.getDayOfMonth() == 1 && portfolio.getMonthlyDeposit() != 0) {
                portfolio.setCashValue(portfolio.getCashValue() + portfolio.getMonthlyDeposit());
                log.info("Monthly deposit added ($" + portfolio.getMonthlyDeposit() + ")");
            }

            portfolio.resetPrices();
            if (setHistoricalData(today) && isMarketOpen(today)) {
                portfolio.adjustMultipliers();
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
                log.warn("Could not update historical data, will skip today");
            }
        }
    }

    private boolean isMarketOpen(LocalDate today) {
        // TODO Implement and test market calendar
        return true;
    }

    private boolean setHistoricalData(LocalDate today) throws NoPriceException {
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
                    throw new NoPriceException("Missing price for " + symbol + " at " + today);
                } else {
                    stockInfo.setPrice(price);
                }
            }
            return true;
        }
        return false;
    }

    public void fetchHistory(LocalDate start, int days) throws RunnableException, NoPriceException {
        log.info("fetchHistory(" + start + ", "+ days +")");

        int d=days;
        LocalDate tmpDate = start;
        while (d > 365) {
            d -= 365;
            LocalDate finalStart = tmpDate;
            historyUpdated = false;
            PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestPriceHistory(finalStart, 365));
            validatePrices(finalStart, 365);
            tmpDate = tmpDate.plusDays(365);
        }
        int finalD = d;
        LocalDate finalStart1 = start;
        historyUpdated = false;
        PortfolioUtils.waitAndRetry(() -> (historyUpdated), () -> requestPriceHistory(finalStart1, finalD));

        validatePrices(start, days);
    }

    private void validatePrices(LocalDate start, int days) throws NoPriceException {
        int errors = 0;

        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
            String symbol = stockInfo.getSymbol();
            errors += priceCache.hasDataFor(symbol, start, days);
        }
        if (errors > 0) { // TODO create testcase w mockito
            throw new NoPriceException("Could not find prices");
        }
    }

    private void requestPriceHistory(LocalDate start, int days) throws ConnectionException {
//        String queryTime = PortfolioUtils.dateTimeFormatter.format(start);
        String stocks = portfolioManager.getPortfolio().getStocks().stream().map(StockInfo::getSymbol).collect(Collectors.joining(","));
        log.info("requestPriceHistory (" + start.format(PortfolioUtils.dateDashFormatter) + ", " + days + ", " + historyType + ") - " + stocks);

        boolean needsFetch = false;
        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {//            stockInfo.nextId();
            LocalDate tmpDate = start.plusDays(days);
            String queryTime = PortfolioUtils.dateNumbersOnlyFormatter.format(tmpDate) + " 16:00:00";
            if (!priceCache.hasCachedPrices(stockInfo.getSymbol(), start, tmpDate)) {
                if (!SimpleWrapper.mainClient().isConnected()) {
                    throw new ConnectionException("Client is not connected");
                }
                needsFetch = true;
                completed.put(stockInfo.getId(), false);
                // TODO Improve handling of reqIds, multiple
                log.info("requestHistory " + stockInfo.getId() + " " + stockInfo.getSymbol() + " " + queryTime + " " + days);
                SimpleWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                        days + " D", "1 day", historyType, 1, 1,
                        false, null);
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

            LocalDate date = LocalDate.parse(bar.time(), PortfolioUtils.dateNumbersOnlyFormatter);
            priceCache.put(stockInfo.getSymbol(), date, bar);
            completed.put(reqId, true);
        } else {
            log.error("historicalData cannot find symbol for reqid " + reqId);
        }
    }

    public synchronized void historicalDataEnd(int reqId, String startDateStr, String endDateStr) {
        if (completed.get(reqId)) {
            completed.remove(reqId);
            log.info("** historicalDataEnd reqId = " + reqId + ", startDateStr = " + startDateStr + ", endDateStr = " + endDateStr);
            priceCache.setCachedPrices(portfolioManager.getPortfolio().getStockInfoById(reqId).getSymbol(),
                    LocalDate.parse(startDateStr, PortfolioUtils.dateTimeFormatter),
                    LocalDate.parse(endDateStr,   PortfolioUtils.dateTimeFormatter));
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

    private void reqHeadTimestamps() throws ConnectionException {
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

    public String jsonStringPriceCache() {
        return priceCache.jsonStringPriceCache();
    }

    public PortfolioHistory getChanges() {
        return changeHistory;
    }

}