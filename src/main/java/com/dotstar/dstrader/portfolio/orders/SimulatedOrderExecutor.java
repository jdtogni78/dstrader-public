package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.portfolio.exceptions.InsufficientCashException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderActionException;
import com.dotstar.dstrader.portfolio.exceptions.OrderIdException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class SimulatedOrderExecutor extends OrderExecutor {
    static final Logger log = LogManager.getLogger("SimulatedOrderExecutor");
    private Portfolio portfolio;

    public SimulatedOrderExecutor(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void placeOrder(StockOrder so) throws RunnableException, OrderIdException, InvalidOrderActionException, InsufficientCashException {
        super.placeOrder(so);

        StockInfo stockInfo = so.stockInfo;
        int sell;
        String action = so.order.getAction();
        if (action.equals("BUY")) {
            sell = -1;
        } else if (action.equals("SELL")) {
            sell = 1;
        } else {
            throw new InvalidOrderActionException("invalid order action " + action); // TODO Duplicate
        }

        double quantity = -sell * so.order.totalQuantity();
        double totalPrice = sell * stockInfo.getPriceOf(so.order.totalQuantity());
        log.debug("placeOrder position = " + stockInfo.getPosition() + " action = " + action + " totalPrice = " + totalPrice + " quantity = " + quantity);
        if (portfolio.getAvailableCash() + totalPrice >= 0) {
            portfolio.setCashValue(portfolio.getCashValue() + totalPrice);
            stockInfo.setPosition(stockInfo.getPosition() + quantity);
        } else {
            throw new InsufficientCashException("Order will violate cash reserve"); // TODO Duplicate
        }
    }

    @Override
    public void cancelOrder(StockOrder stockOrder) {
        throw new RuntimeException("NOT IMPLEMENTED");
    }
}