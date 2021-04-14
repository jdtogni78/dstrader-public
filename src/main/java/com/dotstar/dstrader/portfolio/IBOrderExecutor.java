package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.StockOrder;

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
