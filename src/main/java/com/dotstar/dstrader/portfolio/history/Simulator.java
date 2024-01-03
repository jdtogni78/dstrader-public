package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.SimulatedOrderExecutor;
import com.ib.client.Order;

import java.time.LocalDateTime;
import java.util.ArrayList;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Simulator {

    private final PriceCache priceCache;
    private ArrayList<StockOrder> orders = new ArrayList<>();
    private SimulatedOrderExecutor executor;
    static final Logger log = LogManager.getLogger("Simulator");

    public Simulator(Portfolio portfolio, PriceCache priceCache, OrderStatusController orderStatusController) {
        executor = new SimulatedOrderExecutor(portfolio, this, priceCache, orderStatusController);
        this.priceCache = priceCache;
    }

    public void addOrder(StockOrder so) {
        orders.add(so);
    }
    public void removeOrderById(Integer orderId) {
        orders.removeIf(so -> so.order.orderId() == orderId);
    }

    public void executePendingOrders(LocalDateTime lastDay, LocalDateTime today) throws InsufficientCashException,
            InvalidOrderTypeException, RunnableException, OrderIdException, UnsupportedOrderActionException, CannotCreateStockInfo {
        ArrayList<StockOrder> tmpOrders = (ArrayList<StockOrder>) orders.clone();
        for (StockOrder stockOrder : tmpOrders) {
            Order order = stockOrder.order;
            log.info("*** PENDING ORDER: " + order.orderType() + " " + order.action() + " " + order.totalQuantity() + " " + order.trailStopPrice() + " " + order.trailingPercent());
        }
        for (StockOrder stockOrder : tmpOrders) {
            if (executor.shouldExecutePendingOrder(lastDay, today, stockOrder)) {
                executor.triggerPendingOrder(stockOrder);
                orders.remove(stockOrder);
            }
        }
    }

    public SimulatedOrderExecutor getOrderExecutor() {
        return executor;
    }

    public boolean hasOrder(StockOrder so) {
        return orders.contains(so);
    }
}
