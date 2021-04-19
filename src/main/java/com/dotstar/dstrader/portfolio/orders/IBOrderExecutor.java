package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.portfolio.Portfolio;

public class IBOrderExecutor extends OrderExecutor {
    public IBOrderExecutor(Portfolio portfolio) {
        super(portfolio);
    }

    public void placeOrder(StockOrder so) throws Exception {
        int orderId = portfolio.getNextOrderId();
//        SimpleWrapper.mainClient().placeOrder(orderId, so.stockInfo.getContract(), so.order);
        throw new Exception("not implemented");
    }

}
