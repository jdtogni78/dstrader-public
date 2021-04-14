package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.StockOrder;

public class SimulatedOrderExecutor extends OrderExecutor {
    public SimulatedOrderExecutor(Portfolio portfolio) {
        super(portfolio);
    }

    public void placeOrder(StockOrder so) throws Exception {
        StockInfo stockInfo = portfolio.getStockInfoBySymbol(so.stockInfo.getSymbol());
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
        double totalPrice = sell * so.order.totalQuantity() * stockInfo.getPrice();
        System.out.println("position = " + stockInfo.getPosition());
        System.out.println("action = " + action);
        System.out.println("totalPrice = " + totalPrice);
        System.out.println("quantity = " + quantity);
        if (portfolio.getAvailableCash() + totalPrice >= 0) {
            portfolio.setCashValue(portfolio.getCashValue() + totalPrice);
            stockInfo.setPosition(stockInfo.getPosition() + quantity);
        } else {
            throw new Exception("Order will violate cash reserve");
        }
    }
}
