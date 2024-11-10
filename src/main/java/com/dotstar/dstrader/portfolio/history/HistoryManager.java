package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Bar;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

public abstract class HistoryManager implements HistoricalDateListener {
    protected static final Logger log = LogManager.getLogger("HistoryManager");

    protected final PortfolioManager portfolioManager;
    protected final Map<Integer, Boolean> completed = new HashMap<>();
    protected final PriceCache priceCache = PriceCache.mainCache();

    protected final IBWrapper ibWrapper;
    protected boolean suppressNoPrices = false;
    protected boolean historyUpdated = false;

    public HistoryManager(PortfolioManager portfolioManager) {
        this.portfolioManager = portfolioManager;
        this.ibWrapper = portfolioManager.getIbWrapper();
//        log.setLevel(Level.DEBUG);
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
            try {
                return LocalDateTime.parse(dateTime, PortfolioUtils.dateTimeFormatterB);
            } catch (Exception e1) {
                DateTimeFormatter formatterWithZone = DateTimeFormatter.ofPattern("yyyyMMdd HH:mm:ss z");
                ZonedDateTime zonedDateTime = ZonedDateTime.parse(
                        dateTime,
                        formatterWithZone.withZone(ZoneId.of("America/Los_Angeles"))
                );
                return zonedDateTime.toLocalDateTime();
            }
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

}