package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.portfolio.StockInfo;
import com.ib.client.Order;

public class StockOrder {
    public StockInfo stockInfo;
    public Order order;
    public boolean started;

    public StockOrder(StockInfo stockInfo, Order order) {
        this.stockInfo = stockInfo;
        this.order = order;
    }
}
