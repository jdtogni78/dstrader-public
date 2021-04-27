package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import org.apache.log4j.LogManager;
import org.apache.log4j.Logger;

public class SimulatedOrderExecutor extends OrderExecutor {
    static final Logger log = LogManager.getLogger("SimulatedOrderExecutor");
    private Portfolio portfolio;

    public SimulatedOrderExecutor(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void placeOrder(StockOrder so) throws Exception {
        super.placeOrder(so);
        StockInfo stockInfo = so.stockInfo;
        int sell;
        String action = so.order.getAction();
        if (action.equals("BUY")) {
            sell = -1;
        } else if (action.equals("SELL")) {
            sell = 1;
        } else {
            throw new Exception("invalid order action " + action);
        }
        double quantity = -sell * so.order.totalQuantity();
        double totalPrice = sell * stockInfo.getPriceOf(so.order.totalQuantity());
        log.debug("placeOrder position = " + stockInfo.getPosition() + " action = " + action + " totalPrice = " + totalPrice + " quantity = " + quantity);
        if (portfolio.getAvailableCash() + totalPrice >= 0) {
            portfolio.setCashValue(portfolio.getCashValue() + totalPrice);
            stockInfo.setPosition(stockInfo.getPosition() + quantity);
        } else {
            throw new Exception("Order will violate cash reserve");
        }
    }
}
