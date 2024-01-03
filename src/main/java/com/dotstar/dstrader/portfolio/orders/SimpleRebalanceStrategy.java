package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.ib.client.Order;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class SimpleRebalanceStrategy extends BaseStrategy {

    static Logger log = LogManager.getLogger();

    public SimpleRebalanceStrategy(IBWrapper ibWrapper, Portfolio portfolio) {
        setPortfolio(portfolio);
        this.executor = new IBOrderExecutor(ibWrapper);
        this.orderStatusController = ibWrapper.getOrderStatusController();
    }

    public Plan createTradingPlan(boolean dueByDate) throws NoPortfolioException {
        plan = new Plan();
        double totalMarketValue = portfolio.updateTotalMarketValue();
        for (StockInfo stockInfo : portfolio.getStocks()) {
            Order order = rebalance(stockInfo, totalMarketValue, dueByDate);
            if (order != null) {
                plan.add(new StockOrder(stockInfo, order));
            }
        }
        log.info(plan.json());
        return plan;
    }

    public static Order rebalance(StockInfo stockInfo, double totalMarketValue, boolean dueByDate) {
        // do not trade if its not due by date & has not changed much (50% of deviation)
        if (!dueByDate && !stockInfo.needsRebalance(0.5)) {
            SimpleRebalanceStrategy.log.info(stockInfo.getSymbol() + " has not changed enough, no order will be created");
            return null;
        }
        double targetValue = stockInfo.getTargetShare() * totalMarketValue;
        double change = targetValue - stockInfo.getMarketValue();

        if (!OrderUtils.shouldOrder(stockInfo, targetValue, change)) {
            return null;
        } else {
            Order order = OrderUtils.createMarketOrder(stockInfo, change);
            return order;
        }
    }

    public void executePlan(Plan plan) throws HasOpenOrderException, UnsupportedOrderActionException,
            InvalidOrderQuantityException, InsufficientCashException, RunnableException, OrderIdException,
            InvalidOrderSizeException, InvalidOrderTypeException {
        plan.validate();

        if (orderStatusController.hasOpenOrders()) {
            RunReport.runError("Refusing to issue more orders with other orders open");
            throw new HasOpenOrderException("Refusing to issue more orders with other orders open");
        }

        super.executePlan(plan);
    }
}
