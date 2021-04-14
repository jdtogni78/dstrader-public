package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;

import java.util.HashSet;
import java.util.Set;

public class PriceUpdateManager {
    private Portfolio portfolio;
    private Set<Integer> snapshotComplete = new HashSet<>();

    public PriceUpdateManager(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void startUpdateMissingPrices() {
        portfolio.getStocks().forEach(stockInfo -> {
            if (stockInfo.getPrice() == 0) {
                SimpleWrapper.mainClient().reqMktData(stockInfo.getId(), stockInfo.getContract(), "", true,
                        false, null);
                snapshotComplete.remove(stockInfo.getId());
            }
        });
    }

    public void updateMissingPrices() throws Exception {
        SimpleWrapper.validateConnection();
        for (int datatype = 1; datatype < 4; datatype++) {
            SimpleWrapper.mainClient().reqMarketDataType(datatype);

            PortfolioUtils.waitAndRetry(() -> (!haveMissingPrices()), () -> {startUpdateMissingPrices();});
            if (!haveMissingPrices()) {
                return;
            }
        }

        System.out.println(Portfolio.mainPortfolio().jsonStocks());
        throw new Exception("updateMissingPrices failed to update prices");
    }

    private boolean haveMissingPrices() {
        boolean missing = false;
        for (StockInfo stock : Portfolio.mainPortfolio().getStocks()) {
            missing |= (stock.getPrice() == 0);
        }
        return missing;
    }

    public synchronized void tickPrice(int tickerId, int field, double price) {
        System.out.println("tickPrice tickerId = " + tickerId + ", field = " + field + ", price = " + price);
        // last close or last traded
        if (field == TickType.DELAYED_CLOSE_PRICE.field ||
                field == TickType.CLOSE_PRICE.field ||
                field == TickType.LAST_PRICE.field ||
                field == TickType.DELAYED_LAST_PRICE.field) {
            StockInfo stockInfo = portfolio.getStocksInfoById(tickerId);
            if (stockInfo != null) {
                stockInfo.setPrice(price, TickType.valueOf(field));
            }
        }
    }
    public void tickSnapshotEnd(int tickerId) {
        System.out.println("tickSnapshotEnd tickerId = " + tickerId);
        snapshotComplete.add(tickerId);
    }

    public boolean hasSnapshotEnd(int tickerId) {
        return snapshotComplete.contains(tickerId);
    }

}
