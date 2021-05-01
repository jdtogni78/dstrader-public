package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.TickType;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.log4j.Logger;

import java.util.HashSet;
import java.util.Set;

public class PriceUpdateManager {
    private Portfolio portfolio;
    private Set<Integer> snapshotComplete = new HashSet<>();
    static Logger log = Logger.getLogger("PriceUpdateManager");

    public PriceUpdateManager(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void startUpdateMissingPrices() {
        portfolio.getStocks().forEach(stockInfo -> {
            if (stockInfo.getPrice() == 0) {
                RunReport.log.info("startUpdateMissingPrices " + stockInfo.getSymbol());
                SimpleWrapper.mainClient().reqMktData(stockInfo.getId(), stockInfo.getContract(), "", true,
                        false, null);
                snapshotComplete.remove(stockInfo.getId());
            }
        });
    }

    public void updateMissingPrices() throws RunnableException, NoPriceException {
        SimpleWrapper.validateConnection();
        for (int datatype = 1; datatype < 4; datatype++) {
            SimpleWrapper.mainClient().reqMarketDataType(datatype);

            PortfolioUtils.waitAndRetry(() -> (!haveMissingPrices()), () -> {startUpdateMissingPrices();});
            if (!haveMissingPrices()) {
                return;
            }
        }

        log.debug(portfolio.jsonStocks());
        throw new NoPriceException("updateMissingPrices failed to update prices");
    }

    private boolean haveMissingPrices() {
        boolean missing = false;
        for (StockInfo stockInfo : portfolio.getStocks()) {
            missing |= (stockInfo.getPrice() == 0);
            if (missing) {
                RunReport.log.error("haveMissingPrices " + stockInfo.getSymbol());
            } else {
                RunReport.log.info("haveMissingPrices ok " + stockInfo.getSymbol());
            }
        }
        return missing;
    }

    public synchronized void tickPrice(int tickerId, int field, double price) {
        log.debug("tickPrice tickerId = " + tickerId + ", field = " + field + ", price = " + price);
        // last close or last traded
        if (field == TickType.DELAYED_CLOSE_PRICE.field ||
                field == TickType.CLOSE_PRICE.field ||
                field == TickType.LAST_PRICE.field ||
                field == TickType.DELAYED_LAST_PRICE.field) {
            StockInfo stockInfo = portfolio.getStockInfoById(tickerId);
            if (stockInfo != null) {
                stockInfo.setPrice(price, TickType.valueOf(field));
            }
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
