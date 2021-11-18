package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.HasOpenOrderException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.OrderUpdate;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.ib.client.OrderStatus;

public class SimpleRebalanceStrategyEx extends SimpleRebalanceStrategy {
    private int fillTimeout = 10*60*1000;

    public SimpleRebalanceStrategyEx(IBWrapper ibWrapper, Portfolio portfolio) {
        super(ibWrapper, portfolio);
    }

    public SimpleRebalanceStrategyEx(Portfolio portfolio, OrderExecutor executor) {
        super(portfolio, executor);
    }

    public void fillOrCancel(Plan plan) throws HasOpenOrderException, RunnableException {
        orderStatusController.updateOpenOrders();

        // wait 10 min to fill market orders, than cancel orders that should fill immediately (stocks)
        // funds are not going to be cancelled initially, but if we cancel any stock order, will cancel all orders
        boolean filled = orderStatusController.waitForPlanOrderStatus(plan, OrderStatus.Filled);
        if (!filled) {
            String message = "Cancelling unfilled orders that also timed out";
            log.error(message);
            RunReport.log.error(message);
            int count = cancelUnfilledOrders(plan);
            if (count > 0) {
                RunReport.log.error("As we cancelled one stock order, will give up on all other orders (mutual funds)");
                cancelAllOrders(plan);
            }
        }
    }

    private void cancelAllOrders(Plan plan) {
        for (StockOrder stockOrder : plan.getOrders()) {
            if (stockOrder.getStatuses().stream().map(OrderUpdate::canCancel).count() > 0) {
                executor.cancelOrder(stockOrder);
            }
        }
    }

    private int cancelUnfilledOrders(Plan plan) {
        int count = 0;
        for (StockOrder stockOrder : plan.getOrders()) {
            if (stockOrder.shouldCancel()) {
                executor.cancelOrder(stockOrder);
                count++;
            }
        }
        return count;
    }

    public int getFillTimeout() {
        return fillTimeout;
    }

    public void setFillTimeout(int timeout) {
        this.fillTimeout = timeout;
    }

}
