package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.StockInfo;

public abstract class OrderExecutor {
    final Portfolio portfolio;

    protected OrderExecutor(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public abstract void placeOrder(StockOrder so) throws Exception;

    public void canPlaceOrder(StockOrder so) throws Exception {
        StockInfo stockInfo = portfolio.getStockInfoBySymbol(so.stockInfo.getSymbol());
        String action = so.order.getAction();
        double quantity = so.order.totalQuantity();
        if (action.equals("BUY")) {
        } else if (action.equals("SELL")) {
            if (quantity > stockInfo.getPosition()) {
                throw new Exception("Trying to sell (" + quantity + ") more than position: " + stockInfo.getPosition());
            }
        } else {
            throw new Exception("invalid order action " + action);
        }
    }
}
