package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import lombok.Getter;
import lombok.Setter;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

import static java.time.temporal.ChronoUnit.DAYS;

public abstract class SimulatedHistoryManager extends HistoryManager {
    protected static final Logger log = LogManager.getLogger("HistoryManager");
    protected final PortfolioHistory changeHistory = new PortfolioHistory();
    @Getter
    protected final PortfolioHistory history = new PortfolioHistory();

    @Setter private int timeout = 2*1000;
    @Setter private int retries = 7;
    //    private String historyType = "MIDPOINT";
    @Setter private String historyType = "TRADES";
//    private String historyType = "ADJUSTED_LAST";

    public SimulatedHistoryManager(PortfolioManager portfolioManager) {
        super(portfolioManager);
    }

    public void simulate(LocalDateTime start, LocalDate end) throws Exception {
        int days = (int) DAYS.between(start.toLocalDate(), end);
        simulate(start, days);
    }

    public void simulate(LocalDateTime start, int days) throws Exception {

        Portfolio portfolio = portfolioManager.getPortfolio();
        startSimulation();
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

            presetDay(today, portfolio);

            portfolio.printBasics(Level.DEBUG);
            portfolio.resetPrices();
            if (isMarketOpen(today) && setHistoricalData(today)) {
                simulateDayLoop(portfolio, today, lastDay);
                lastDay = today;
            } else {
                log.warn("Could not update historical data, will skip today");
            }
            portfolio.setMaxCashLastYear(
                    Math.max(portfolio.getCashTargetValue() + portfolio.getCashReserve(),
                            portfolio.getMaxCashLastYear()));
        }
    }

    protected void simulateDayLoop(Portfolio portfolio, LocalDateTime today, LocalDateTime lastDay) throws Exception {
        portfolio.adjustMultipliers();
        portfolio.updateTotalMarketValue();
        history.put(today, portfolio, "before");

        simulateDay(portfolio, lastDay, today);
        lastDay = today;
        return;
    }

    protected abstract void startSimulation();

    protected abstract void simulateDay(Portfolio portfolio, LocalDateTime lastDay, LocalDateTime today)
            throws Exception;

    protected abstract void presetDay(LocalDateTime today, Portfolio portfolio);

    protected boolean isMarketOpen(LocalDateTime today) {
        // TODO Implement and test market calendar
        return true;
    }

    private boolean setHistoricalData(LocalDateTime today) throws NoPriceException {
        suppressNoPrices = false;
        return this.setHistoricalData(today, suppressNoPrices);
    }

    protected boolean setHistoricalData(LocalDateTime today, boolean suppressNoPrices) throws NoPriceException {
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

    public String jsonStringPriceCache() {
        return priceCache.jsonStringPriceCache();
    }

    public PortfolioHistory getChanges() {
        return changeHistory;
    }

}