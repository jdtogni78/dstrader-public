package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Order;
import com.ib.client.OrderStatus;

import java.util.ArrayList;
import java.util.List;

public class StockOrder {
    public StockInfo stockInfo;
    public Order order;
    public boolean started;
    private List<OrderUpdate> statuses = new ArrayList<>();

    public StockOrder(StockInfo stockInfo, Order order) {
        this.stockInfo = stockInfo;
        this.order = order;
    }

    public void report() {
        StockOrder so = this;
        RunReport.log.info(
                "order: " + so.order.orderId() + " " +
                        "symbol:" + so.stockInfo.getSymbol() + " " +
                        "action:" + so.order.action() + " " +
                        "orderType:" + so.order.orderType() + " " +
                        "quantity:" + so.order.totalQuantity() + " " +
                        "estimated price:" + so.stockInfo.getPrice() + " " +
                        (so.stockInfo.getMultiplier()!=1? "multiplier:" + so.stockInfo.getMultiplier() + " ":"") +
                        "estimated total:" + so.stockInfo.getPriceOf(so.order.totalQuantity()));
    }

    public void addUpdate(OrderUpdate update) {
        statuses.add(update);
    }
}
