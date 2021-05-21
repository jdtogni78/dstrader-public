package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Order;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public abstract class OrderExecutor {
    static Logger log = LogManager.getLogger("OrderExecutor");

    public void placeOrder(StockOrder so) throws RunnableException, OrderIdException, InvalidOrderActionException, InsufficientCashException {
        so.started = true;
        so.orderPlacedTimestamp = System.currentTimeMillis();

        Portfolio portfolio = so.stockInfo.getPortfolio();
        double totalPrice = so.stockInfo.getPriceOf(so.order.totalQuantity());
        if (so.order.action() == Types.Action.BUY && (portfolio.getAvailableCash() - totalPrice < 0)) {
            throw new InsufficientCashException("Order will violate cash reserve");
        }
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
                String message = "Trying to sell (" + quantity + ") more than position: " + stockInfo.getPosition();
                RunReport.log.error(message);
                throw new InvalidOrderQuantityException(message);
            }
        } else {
            String message = "Invalid order action " + action;
            RunReport.log.error(message);
            throw new InvalidOrderActionException(message);
        }
    }

    public void cancelOrder(StockOrder stockOrder) {
        String message = "Cancel order " + stockOrder.order.orderId() + " for " + stockOrder.stockInfo.getSymbol();
        RunReport.log.error(message);
        log.info(message);
    }
}
