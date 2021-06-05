package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.TickType;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class PriceUpdateManager {
    private Portfolio portfolio;
    private Set<Integer> snapshotComplete = new HashSet<>();
    static final Logger log = LogManager.getLogger("PriceUpdateManager");

    public PriceUpdateManager(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void startUpdateMissingPrices() throws ConnectionException {
        for (StockInfo stockInfo : portfolio.getStocks()) {
            if (stockInfo.getPrice() == 0) {
                IBWrapper.validateConnection();
                RunReport.log.info("Requesting prices for " + stockInfo.getSymbol());
                IBWrapper.mainClient().reqMktData(stockInfo.getId(), stockInfo.getContract(), "", true,
                        false, null);
                snapshotComplete.remove(stockInfo.getId());
            } else {
                log.info("Already have prices for " + stockInfo.getSymbol());
            }
        }
    }

    public void updateMissingPrices() throws RunnableException, NoPriceException {
        IBWrapper.validateConnection();
        for (int datatype = 1; datatype < 4; datatype++) {
            IBWrapper.mainClient().reqMarketDataType(datatype);

            PortfolioUtils.waitAndRetry(() -> (!haveMissingPrices()), () -> {startUpdateMissingPrices();});

            reportFoundPrices();
            portfolio.updateTotalMarketValue();
            log.debug(portfolio.jsonStocks());

            if (!haveMissingPrices()) {
                return;
            }
        }

        throw new NoPriceException("updateMissingPrices failed to update prices");
    }

    private boolean haveMissingPrices() {
        Stream<String> missing = portfolio.getStocks().stream()
                .filter(stockInfo -> stockInfo.getPrice() == 0)
                .map(StockInfo::getSymbol);
        return missing.count() > 0;
    }

    private void reportFoundPrices() {
        String missing = portfolio.getStocks().stream()
                .filter(stockInfo -> stockInfo.getPrice() == 0)
                .map(StockInfo::getSymbol).collect(Collectors.joining(","));
        if (missing.length() > 0) {
            RunReport.runError("Missing prices for " + missing);
        } else {
            RunReport.runError("No prices missing");
        }

        String having = portfolio.getStocks().stream()
                .filter(stockInfo -> stockInfo.getPrice() > 0)
                .map(StockInfo::getSymbol).collect(Collectors.joining(","));
        if (having.length() > 0) {
            RunReport.log.info("Have prices for " + having);
        }
    }

    public synchronized void tickPrice(int tickerId, int field, double price) {
        log.debug("tickPrice tickerId = " + tickerId + ", field = " + field + ", price = " + price);
        // last close or last traded
        StockInfo stockInfo = portfolio.getStockInfoById(tickerId);
        if (stockInfo != null) {
            TickType tick = TickType.valueOf(field);
            if (tick != null) {
                switch (tick) {
                    case DELAYED_CLOSE_PRICE, CLOSE_PRICE, LAST_PRICE, DELAYED_LAST_PRICE:
                        stockInfo.setPrice(price, TickType.valueOf(field));
                }
            }
            stockInfo.addPriceInfo(field, price);
        }
    }
    public void tickSnapshotEnd(int tickerId) {
        log.debug("tickSnapshotEnd tickerId = " + tickerId);
        snapshotComplete.add(tickerId);
    }

    public boolean hasSnapshotEnd(int tickerId) {
        return snapshotComplete.contains(tickerId);
    }

}
