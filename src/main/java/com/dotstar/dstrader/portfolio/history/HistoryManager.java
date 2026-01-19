package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.ContractListener;
import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.OptionsListener;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Bar;
import com.ib.client.Contract;
import com.ib.client.ContractDetails;
import lombok.Setter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static java.time.temporal.ChronoUnit.DAYS;

public class HistoryManager implements HistoricalDateListener, ContractListener, OptionsListener {
    protected static final Logger log = LogManager.getLogger("HistoryManager");

    @Setter private int timeout = 2*1000;
    @Setter private int retries = 7;
    @Setter private String historyType = "TRADES";
    //    private String historyType = "MIDPOINT";
//    private String historyType = "ADJUSTED_LAST";

    protected final PortfolioManager portfolioManager;
    protected final Map<Integer, Boolean> completed = new HashMap<>();
    protected final PriceCache priceCache = PriceCache.mainCache();

    protected final IBWrapper ibWrapper;
    protected boolean suppressNoPrices = false;
    protected boolean historyUpdated = false;
    private StockInfo myStockInfo;
    private boolean changed;

    public HistoryManager(PortfolioManager portfolioManager) {
        this.portfolioManager = portfolioManager;
        this.ibWrapper = portfolioManager.getIbWrapper();
//        log.setLevel(Level.DEBUG);
    }

    @Override
    public synchronized void historicalData(int reqId, Bar bar) {
        changed = true;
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

    @Override
    public synchronized void historicalDataEnd(int reqId, String startDateStr, String endDateStr) {
        log.debug("historicalDataEnd");
        if (completed.get(reqId) == null) {
            log.error("Request id not being processed " + reqId);
            return;
        }
        if (completed.get(reqId)) {
            ibWrapper.mainClient().cancelHistoricalData(reqId);
            ibWrapper.clearHistoricalDataRequest(reqId);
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

    @Override
    public synchronized void historicalDataUpdate(int reqId, Bar bar) {
        changed = true;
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

    @Override
    public synchronized void headTimestamp(int reqId, String headTimestamp) {
        StockInfo stockInfo = portfolioManager.getPortfolio().getStockInfoById(reqId);
        log.debug("headTimestamp " + reqId + " " + stockInfo.getSymbol() + " " + headTimestamp);
        stockInfo.setHeadTimestamp(headTimestamp);
    }

    public synchronized boolean isHistoryUpdated() {
        return historyUpdated;
    }

    public void findOptions(double strike, String lastTrade, boolean includeExpired) throws RunnableException {
        ibWrapper.setContractListener(this);
        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
            myStockInfo = stockInfo;
            PortfolioUtils.waitAndRetry(ibWrapper, this::gotContractId, () -> {
                ibWrapper.mainClient().reqContractDetails(stockInfo.getId(), stockInfo.getContract());
            });
            if (myStockInfo.getContract().conid() == 0) {
                throw new RunnableException("No contract id for " + myStockInfo.getSymbol());
            }
            PortfolioUtils.waitAndRetry(ibWrapper, this::hasOptions, () -> {
                try {
                    reqOptions(stockInfo, strike, lastTrade, includeExpired);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
        }
    }

    public void reqOptions(StockInfo stockInfo, double strike, String lastTrade, boolean includeExpired) throws CannotCreateStockInfo {
        Contract optionContract = stockInfo.getOptionContract();
        System.out.println("optionContract = " + optionContract);

        ibWrapper.setOptionsListener(this);
        ibWrapper.mainClient().reqSecDefOptParams(stockInfo.getId(),
                stockInfo.getSymbol(), "", stockInfo.getType().toString(), stockInfo.getContract().conid());
    }

    public boolean hasOptions() {
//        boolean hasOptions = false;
//        return myStockInfo.getOptions();
        return true;
    }

    public boolean gotContractId() {
        try {
            return myStockInfo.getContract().conid() != 0;
        } catch (CannotCreateStockInfo e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void contractDetails(int reqId, ContractDetails contractDetails) {
        try {
            myStockInfo.getContract().conid(contractDetails.conid());
        } catch (CannotCreateStockInfo e) {
            throw new RuntimeException(e);
        }
    }
    @Override
    public void contractDetailsEnd(int reqId) {
        log.debug("contractDetailsEnd " + reqId);
    }

    @Override
    public void securityDefinitionOptionalParameter(int reqId, String exchange, int underlyingConId, String tradingClass, String multiplier, Set<String> expirations, Set<Double> strikes) {
        log.debug("securityDefinitionOptionalParameter " + reqId);
        LocalDate myExp = LocalDate.now();
        Stream<String> sorted = expirations.stream().sorted();
        // find date closest to 180 days (but not over)
        for (String expiration : sorted.toList()) {
            LocalDate date = LocalDate.parse(expiration, PortfolioUtils.dateNumbersOnlyFormatter);
            int days = LocalDate.now().until(date).getDays();
            // get any date, keep the closest to 180 days
            if (days < 180) {
                myExp = date;
            } else {
                break;
            }
        }
        int days = LocalDate.now().until(myExp).getDays();
        log.debug("expiration = " + myExp + " days = " + days);

        double stockPrice = 190.0;
        // expirations = [20240517, 20240328, 20240405, 20240426, 20240719, 20240419, 20240322, 20240315, 20240920, 20241018, 20240412, 20240621, 20260116, 20250117, 20250620],
        // strikes =     [60.0, 65.0, 70.0, 75.0, 80.0, 85.0, 90.0, 95.0, 100.0, 105.0, 110.0, 115.0, 120.0, 125.0, 130.0, 135.0, 140.0, 145.0, 150.0, 152.5, 155.0, 160.0, 162.5, 165.0, 167.5, 170.0, 172.5, 175.0, 177.5, 180.0, 182.5, 185.0, 187.5, 190.0, 192.5, 195.0, 197.5, 200.0, 202.5, 205.0, 207.5, 210.0, 212.5, 215.0, 217.5, 220.0, 222.5, 225.0, 227.5, 230.0, 235.0, 240.0, 245.0, 250.0, 255.0, 260.0, 265.0, 270.0, 275.0, 280.0, 285.0, 290.0]

        // find strike closest to stock price
        double myStrike = 0.0;
        double diff = 1000.0;
        for (Double strike : strikes) {
            double newDiff = Math.abs(stockPrice - strike);
            if (newDiff < diff) {
                diff = newDiff;
                myStrike = strike;
            }
        }
    }

    @Override
    public void securityDefinitionOptionalParameterEnd(int reqId) {
        log.debug("securityDefinitionOptionalParameterEnd " + reqId);
    }

    public boolean setHistoricalData(LocalDateTime today) throws NoPriceException {
        suppressNoPrices = false;
        return this.setHistoricalData(today, suppressNoPrices, false);
    }

    protected boolean setHistoricalData(LocalDateTime today, boolean suppressNoPrices, boolean quiet) throws NoPriceException {
        if (priceCache.hasDataFor(today)) {
            String debug = "HistData ";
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
                    debug = debug + stockInfo.getSymbol() + "=" + price + ", ";
                    stockInfo.setPrice(price);
                }
            }
            if (!quiet)
                log.debug(debug);
            return true;
        }
        return false;
    }

    public void fetchHistory(LocalDateTime start, LocalDateTime end) throws NoPriceException, RunnableException, IOException, URISyntaxException {
        int days = (int) DAYS.between(start.toLocalDate(), end);
        fetchHistory(start, days);
    }

    public void fetchHistory(LocalDateTime start, long days) throws RunnableException, NoPriceException, IOException, URISyntaxException {
        log.info("fetchHistory(" + start + ", "+ days +")");

        long remainingDays=days;
        LocalDateTime tmpDate = start;
        long fetchDays = 365;

        changed = false;
        while (remainingDays > 0) {
            historyUpdated = false;
            fetchDays = Math.min(fetchDays, remainingDays);
            fetchAndValidateHistory(tmpDate, fetchDays);
            tmpDate = tmpDate.plusDays(fetchDays);
            remainingDays -= fetchDays;
        }
        if (changed) priceCache.save();
    }

    private void fetchAndValidateHistory(LocalDateTime finalStart, long days) throws RunnableException, IOException, URISyntaxException {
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

    private void validatePrices(LocalDateTime start, long days) throws IOException, URISyntaxException {
        int errors = 0;

        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {
            String symbol = stockInfo.getSymbol();
            errors += priceCache.hasDataFor(symbol, start, days);
        }
        if (errors > 0) { // TODO create testcase w mockito
//            throw new NoPriceException("Could not find prices");
        }
    }

    private void requestPriceHistory(LocalDateTime start, long days) throws ConnectionException, CannotCreateStockInfo {
//        String queryTime = PortfolioUtils.dateTimeFormatter.format(start);
//        String stocks = portfolioManager.getPortfolio().getStocks().stream().map(StockInfo::getSymbol).collect(Collectors.joining(","));
//        log.debug("requestPriceHistory (" + start.format(PortfolioUtils.dateDashFormatter) + ", " + days + ", " + historyType + ") - " + stocks);

        boolean needsFetch = false;
        for (StockInfo stockInfo : portfolioManager.getPortfolio().getStocks()) {//            stockInfo.nextId();
            LocalDateTime tmpDate = start.plusDays(days);
            String queryTime = PortfolioUtils.dateTimeFormatter.format(tmpDate) + " America/Los_Angeles";
            if (!priceCache.hasCachedPrices(stockInfo.getSymbol(), start, tmpDate)) {
                ibWrapper.validateConnection();
                needsFetch = true;
                completed.put(stockInfo.getId(), false);
                // TODO Improve handling of reqIds, multiple
//                log.info("requestHistory " + stockInfo.getId() + " " + stockInfo.getSymbol() + " -" + queryTime + "- " +
//                        days + " " + historyType);
                ibWrapper.mainClient().cancelHistoricalData(stockInfo.getId()); // stop prev request
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
                ibWrapper.registerHistoricalDataRequest(stockInfo.getId(), stockInfo.getSymbol(), queryTime, days + " D");
                ibWrapper.mainClient().reqHistoricalData(stockInfo.getId(), stockInfo.getContract(), queryTime,
                        days + " D", "1 day", historyType, 1, 1,
                        false, null);
            } else {
//                log.info("requestPriceHistory already has data for " + stockInfo.getSymbol() + " " + start + " - " + tmpDate);
            }
        }
        if (!needsFetch) {
            historyUpdated = true;
        }
    }

    public String jsonStringPriceCache() {
        return priceCache.jsonStringPriceCache();
    }

}