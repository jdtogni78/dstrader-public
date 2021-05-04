package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.InsufficientCashException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderActionException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderQuantityException;
import com.dotstar.dstrader.portfolio.exceptions.OrderIdException;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.ib.client.Order;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public abstract class OrderExecutor {
    static Logger log = LogManager.getLogger("OrderExecutor");

    public void placeOrder(StockOrder so) throws RunnableException, OrderIdException, InvalidOrderActionException, InsufficientCashException {
        so.started = true;
        so.orderPlacedTimestamp = System.currentTimeMillis();
    }

    public void canPlaceOrder(StockOrder so) throws InvalidOrderQuantityException, InvalidOrderActionException {
        StockInfo stockInfo = so.stockInfo;
        Order order = so.order;

        String action = order.getAction();
        double quantity = order.totalQuantity();
        if (action.equals("BUY")) {
            // no validations here yet
        } else if (action.equals("SELL")) {
            // can sell more than we have
            if (quantity > stockInfo.getPosition()) {
                RunReport.log.error("Trying to sell (" + quantity + ") more than position: " + stockInfo.getPosition());
                throw new InvalidOrderQuantityException("Trying to sell (" + quantity + ") more than position: " + stockInfo.getPosition());
            }
        } else {
            RunReport.log.error("Invalid order action " + action);
            throw new InvalidOrderActionException("Invalid order action " + action);
        }
    }

    public void cancelOrder(StockOrder stockOrder) {
        RunReport.log.error("Cancel order " + stockOrder.order.orderId() + " for " + stockOrder.stockInfo.getSymbol());
        log.info("Cancel order " + stockOrder.order.orderId() + " for " + stockOrder.stockInfo.getSymbol());
    }
}
