package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Order;

public abstract class OrderExecutor {
    public void placeOrder(StockOrder so) throws Exception {
        so.started = true;
    }

    public void canPlaceOrder(StockOrder so) throws Exception {
        StockInfo stockInfo = so.stockInfo;
        Order order = so.order;

        String action = order.getAction();
        double quantity = order.totalQuantity();
        if (action.equals("BUY")) {
        } else if (action.equals("SELL")) {
            if (quantity > stockInfo.getPosition()) {
                RunReport.log.error("Trying to sell (" + quantity + ") more than position: " + stockInfo.getPosition());
                throw new Exception("Trying to sell (" + quantity + ") more than position: " + stockInfo.getPosition());
            }
        } else {
            RunReport.log.error("Invalid order action " + action);
            throw new Exception("Invalid order action " + action);
        }
    }
}
