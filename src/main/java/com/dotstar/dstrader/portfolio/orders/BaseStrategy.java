package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.ib.client.Order;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

public abstract class BaseStrategy {
    static Logger log = LogManager.getLogger();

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
        RunReport.log.info("Cycle day: " + runState.cycleDay() + " date: " + runState.getProcessingDateTime());

        if (portfolio.shouldValidateTradingHours()) {
            TradingHours.validateTradingHours(runState.getProcessingDateTime());
        }

        if (portfolio.needsUpdate()) {
            portfolio.printBasics(Level.DEBUG);

            try {
                createTradingPlan(runState.isDueByDate());
                plan.reportPlan();
                executor.setOrderIds(plan);
                executor.resetOrderStatus();
                executePlan(plan);
            } catch (Exception e) {
                log.error("Error running strategy", e);
            }
        } else {
            log.debug("AM run SKIP");
        }
        return plan;
    }

    public abstract Plan createTradingPlan(boolean dueByDate) throws NoPortfolioException;

    public void executePlan(Plan plan) throws HasOpenOrderException, UnsupportedOrderActionException,
            InvalidOrderQuantityException, InsufficientCashException, RunnableException, OrderIdException,
            InvalidOrderSizeException, InvalidOrderTypeException {
        double cashRequired = plan.calculateCashRequired();
        boolean sellOnly = portfolio.getCashAvailableForTrades() < cashRequired;
        if (sellOnly && allowSellOnly) {
            String msg = "ONLY SELL: Not enough cash available " +
                    PortfolioUtils.currencyFormat.format(portfolio.getCashAvailableForTrades()) + ", needed " +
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

    public OrderStatusController getOrderStatusController() {
        return orderStatusController;
    }

}