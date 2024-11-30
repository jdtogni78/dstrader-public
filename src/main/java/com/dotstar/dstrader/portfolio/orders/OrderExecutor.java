package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.ib.client.Order;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

public abstract class OrderExecutor {
    static Logger log = LogManager.getLogger("OrderExecutor");
    private static boolean dryRun;

    public static void setDryRun(boolean dryRun) {
        OrderExecutor.dryRun = dryRun;
    }

    public static boolean getDryRun() {
        return dryRun;
    }

    public void placeOrder(StockOrder so, double cashAvailable) throws RunnableException, OrderIdException, UnsupportedOrderActionException,
            InsufficientCashException, InvalidOrderTypeException, CannotCreateStockInfo {
        so.started = true;
        so.orderPlacedTimestamp = System.currentTimeMillis();

        // Portfolio portfolio = so.stockInfo.getPortfolio();
        double totalPrice = so.getCost();
//        double cashAvailable = portfolio.getCashAvailableForTrades();
        if (so.order.action() == Types.Action.BUY
                && (cashAvailable - totalPrice < 0)) {
            throw new InsufficientCashException("Order will violate cash available for trades");
        }
    }

    public void canPlaceOrder(StockOrder so) throws InvalidOrderQuantityException, UnsupportedOrderActionException {
        StockInfo stockInfo = so.stockInfo;
        Order order = so.order;

        Types.Action action = order.action();
        double quantity = so.getQuantity();
        switch (action) {
            case BUY -> {
            }
            case SELL -> {
                // can sell more than we have
                if (quantity > stockInfo.getPosition()) {
                    String message = "Trying to sell (" + quantity + ") more than position: " + stockInfo.getPosition();
                    RunReport.loggedError(message);
                    throw new InvalidOrderQuantityException(message);
                }
            }
            default -> {
                UnsupportedOrderActionException e = new UnsupportedOrderActionException(so.order);
                RunReport.loggedError(e.getMessage());
                throw e;
            }
        }
        // no validations here yet
            }

    public void cancelOrder(Order order) {
        cancelOrderById(order.orderId());
    }

    public void cancelOrderById(Integer orderId) {
        String message = "Cancel order " + orderId;
        RunReport.loggedError(message);
        log.info(message);
    }

    public void cancelAllOrders(List<Integer> orders) {
        for (Integer orderId : orders) {
            cancelOrderById(orderId);
        }
    }

    public void resetOrderStatus() {};

    public void setOrderIds(Plan plan) {};
}
