package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.ib.client.Order;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class SimpleRebalanceStrategy {

    static Logger log = LogManager.getLogger("AdjustmentManager");

    private Portfolio portfolio;
    protected final OrderStatusController orderStatusController;
    protected OrderExecutor executor;

    private int ordersPlacedCount;
    private Plan plan;
    private boolean allowSellOnly = true;

    public SimpleRebalanceStrategy(IBWrapper ibWrapper, Portfolio portfolio) {
        this(portfolio, new IBOrderExecutor(ibWrapper));
    }

    public SimpleRebalanceStrategy(Portfolio portfolio, OrderExecutor executor) {
        this.portfolio = portfolio;
        this.executor = executor;
        this.orderStatusController = executor.orderStatusController;
    }

    public boolean isAllowSellOnly() {
        return allowSellOnly;
    }

    public void setAllowSellOnly(boolean allowSellOnly) {
        this.allowSellOnly = allowSellOnly;
    }

    public Plan getPlan() {
        return plan;
    }

    public Plan createRebalancePlan(boolean dueByDate) {
        plan = new Plan();
        double totalMarketValue = portfolio.updateTotalMarketValue();
        for (StockInfo stockInfo : portfolio.getStocks()) {
            Order order = SimpleRebalancingStock.rebalance(stockInfo, totalMarketValue, dueByDate);
            if (order != null) {
                plan.add(new StockOrder(stockInfo, order));
            }
        }
        log.info(plan.json());
        return plan;
    }

    public Plan runStrategy() throws InvalidOrderQuantityException, RunnableException, OrderIdException,
            HasOpenOrderException, InvalidOrderActionException, InsufficientCashException, MarketIsClosedException,
            InvalidOrderSizeException {
        ordersPlacedCount = 0;
        RunState runState = portfolio.getRunState();
        RunReport.log.info("Cycle day: " + runState.cycleDay());

        if (portfolio.shouldValidateTradingHours()) {
            TradingHours.validateTradingHours(runState.getProcessingDateTime());
        }

        if (portfolio.needsUpdate()) {
            portfolio.printBasics(Level.DEBUG);

            createRebalancePlan(runState.isDueByDate());
            plan.reportPlan();
            orderStatusController.reset();
            executePlan(plan);

            // will rely on time-in-force instead of canceling orders
//            if (!portfolio.isSimulation()) {
//                fillOrCancel(plan);
//            }
        } else {
            log.debug("AM run SKIP");
        }
        return plan;
    }

    public void executePlan(Plan plan) throws HasOpenOrderException, InvalidOrderActionException,
            InvalidOrderQuantityException, InsufficientCashException, RunnableException, OrderIdException,
            InvalidOrderSizeException {
        plan.validate();

        if (orderStatusController.hasOpenOrders()) {
            RunReport.runError("Refusing to issue more orders with other orders open");
            throw new HasOpenOrderException("Refusing to issue more orders with other orders open");
        }
        double cashRequired = plan.calculateCashRequired();
        boolean sellOnly = portfolio.getAvailableCash() < cashRequired;
        if (sellOnly && allowSellOnly) {
            String msg = "ONLY SELL: Not enough cash available " +
                    PortfolioUtils.currencyFormat.format(portfolio.getAvailableCash()) + ", needed " +
                    PortfolioUtils.currencyFormat.format(cashRequired);
            RunReport.log.warn(msg);
            log.warn(msg);
        } else {
            sellOnly = false;
        }


        for (StockOrder so : plan.getOrders()) {
            if (sellOnly && so.order.action().toString().equals("BUY")) {
                continue;
            }
            executor.canPlaceOrder(so);
        }

        for (StockOrder so : plan.getOrders()) {
            if (sellOnly && so.order.action().toString().equals("BUY")) {
                continue;
            }

            executor.placeOrder(so);
            this.ordersPlacedCount++;
        }
        portfolio.updateTotalMarketValue();
        portfolio.getRunState().rebalance();
        portfolio.printBasics(Level.DEBUG);
    }


    public void setExecutor(SimulatedOrderExecutor executor) {
        this.executor = executor;
    }

    public int getOrdersPlacedCount() {
        return ordersPlacedCount;
    }

    public void setPortfolio(Portfolio portfolio) {
        this.portfolio = portfolio;
    }
}
