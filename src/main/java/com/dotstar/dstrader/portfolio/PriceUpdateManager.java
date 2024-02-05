package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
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
    static final Logger log = LogManager.getLogger("PriceUpdateManager");
    
    private Portfolio portfolio;
    private IBWrapper ib;
    private Set<Integer> snapshotComplete = new HashSet<>();

    public PriceUpdateManager(IBWrapper ib, Portfolio portfolio) {
        this.ib = ib;
        setPortfolio(portfolio);
    }

    public void startUpdateMissingPrices() throws ConnectionException, CannotCreateStockInfo {
        for (StockInfo stockInfo : portfolio.getStocks()) {
            if (stockInfo.getPrice() == 0) {
                ib.reconnect();
                RunReport.info("Requesting prices for " + stockInfo.getSymbol());
                ib.mainClient().reqMktData(stockInfo.getId(), stockInfo.getContract(), "", true,
                        false, null);
                snapshotComplete.remove(stockInfo.getId());
            } else {
                log.info("Already have prices for " + stockInfo.getSymbol());
            }
        }
    }

    public void updateMissingPrices() throws RunnableException, NoPriceException {
        ib.validateConnection();
        for (int datatype = 1; datatype < 4; datatype++) {
            ib.mainClient().reqMarketDataType(datatype);

            PortfolioUtils.waitAndRetry(ib, () -> (!haveMissingPrices()), () -> {startUpdateMissingPrices();});

            reportFoundPrices(false);
            portfolio.updateTotalMarketValue();
            log.debug(portfolio.jsonStocks());

            if (!haveMissingPrices()) {
                return;
            }
            ib.disconnect();
            ib.reconnect();
        }

        reportFoundPrices(true);
        throw new NoPriceException("updateMissingPrices failed to update prices");
    }

    private boolean haveMissingPrices() {
        Stream<String> missing = portfolio.getStocks().stream()
                .filter(stockInfo -> stockInfo.getPrice() == 0)
                .map(StockInfo::getSymbol);
        return missing.count() > 0;
    }

    private void reportFoundPrices(boolean error) {
        String missing = portfolio.getStocks().stream()
                .filter(stockInfo -> stockInfo.getPrice() == 0)
                .map(StockInfo::getSymbol).collect(Collectors.joining(","));
        if (missing.length() > 0) {
            if (error)
                RunReport.loggedError("Missing prices for " + missing);
            else
                RunReport.loggedWarn("Missing prices for " + missing);
        } else {
            RunReport.info("No prices missing");
        }

        String having = portfolio.getStocks().stream()
                .filter(stockInfo -> stockInfo.getPrice() > 0)
                .map(StockInfo::getSymbol).collect(Collectors.joining(","));
        if (having.length() > 0) {
            RunReport.info("Have prices for " + having);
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

    public void setPortfolio(Portfolio portfolio) {
        this.portfolio = portfolio;
    }
}
