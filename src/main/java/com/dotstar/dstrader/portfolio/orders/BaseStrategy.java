package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.ib.client.Types;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public abstract class BaseStrategy {
    static Logger log = LogManager.getLogger("BaseStrategy");

    protected Portfolio portfolio;
    protected OrderStatusController orderStatusController;
    protected OrderExecutor executor;

    protected int ordersPlacedCount;
    protected Plan plan;
    protected boolean allowSellOnly = true;

    public static BaseStrategy getStrategy(IBWrapper ibWrapper, Portfolio portfolio) {
        if (EasyQuitterStrategy.NAME.equals(portfolio.getStrategyName())) {
            return new EasyQuitterStrategy(ibWrapper, portfolio);
        }
        return new SimpleRebalanceStrategyEx(ibWrapper, portfolio);
    }

    public Plan getPlan() {
        return plan;
    }

    public boolean allowSellOnly() {
        return allowSellOnly;
    }

    public void setAllowSellOnly(boolean allowSellOnly) {
        this.allowSellOnly = allowSellOnly;
    }

    public Plan runStrategy() throws InvalidOrderQuantityException, RunnableException, OrderIdException,
            HasOpenOrderException, UnsupportedOrderActionException, InsufficientCashException, MarketIsClosedException,
            InvalidOrderSizeException, NoPortfolioException, InvalidOrderTypeException {
        ordersPlacedCount = 0;
        RunState runState = portfolio.getRunState();
        RunReport.info("Cycle day: " + runState.cycleDay() + " date: " + runState.getProcessingDateTime());

        if (portfolio.shouldValidateTradingHours()) {
            TradingHours.validateTradingHours(runState.getProcessingDateTime());
        }

        if (portfolio.needsUpdate()) {
            portfolio.printBasics(Level.DEBUG);

            try {
                createTradingPlan(runState.isDueByDate());
                runState.setPhase(RunState.Phase.PLAN_CREATED);
                plan.reportPlan();
                executor.setOrderIds(plan);
                executor.resetOrderStatus();
                if (plan.getOrders().isEmpty()) {
                    log.debug("NO ORDERS, SKIP");
                    runState.setPhase(RunState.Phase.PLAN_SKIPPED);
                } else {
                    executePlan(plan);
                    runState.setPhase(RunState.Phase.PLAN_EXECUTED);
                }
            } catch (Exception e) {
                log.error("Error running strategy", e);
                runState.setPhase(RunState.Phase.PLAN_FAILED);
            }
        } else {
            log.debug("NO NEED TO UPDATE, SKIP");
            runState.setPhase(RunState.Phase.PLAN_SKIPPED);
        }
        return plan;
    }

    public abstract Plan createTradingPlan(boolean dueByDate) throws NoPortfolioException;

    public void executePlan(Plan plan) throws HasOpenOrderException, UnsupportedOrderActionException,
            InvalidOrderQuantityException, InsufficientCashException, RunnableException, OrderIdException,
            InvalidOrderSizeException, InvalidOrderTypeException {
        for (StockOrder so : plan.getOrders()) {
            executor.canPlaceOrder(so);
        }

        double cashAvaliable = portfolio.getCashAvailableForTrades();
        plan.getOrders().sort((o1, o2) -> {
            boolean o1sell = o1.order.action().equals(Types.Action.SELL);
            boolean o2sell = o2.order.action().equals(Types.Action.SELL);
            if (o1sell && o2sell) return 0;
            if (o1sell) return -1;
            return 1;
        });
        for (StockOrder so : plan.getOrders()) {
            //log order
            RunReport.info("***" + so.order.action() + " "
                    + so.stockInfo.getSymbol() + " "
                    + so.order.totalQuantity() + " "
                    + so.order.lmtPrice() + " "
                    + so.order.orderType() + " " + so.order.account());
            log.info("Cash available for trades: " + cashAvaliable + " order cost: " + so.getCost());
            if (cashAvaliable < so.getCost()) {
                continue;
            }

            executor.placeOrder(so, cashAvaliable);
            cashAvaliable -= so.getCost();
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

    public OrderStatusController getOrderStatusController() {
        return orderStatusController;
    }

}