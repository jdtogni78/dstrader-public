package com.dotstar.dstrader.portfolio.orders;

import java.util.Random;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.HasOpenOrderException;
import com.dotstar.dstrader.portfolio.exceptions.InsufficientCashException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderQuantityException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderSizeException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderTypeException;
import com.dotstar.dstrader.portfolio.exceptions.MarketIsClosedException;
import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.exceptions.OrderIdException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.exceptions.UnsupportedOrderActionException;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.ib.client.Types;

import lombok.Getter;
import lombok.Setter;

public abstract class BaseStrategy {
    static Logger log = LogManager.getLogger("BaseStrategy");

    @Setter protected Portfolio portfolio;
    @Getter protected OrderStatusController orderStatusController;
    @Setter protected OrderExecutor executor;

    @Getter protected int ordersPlacedCount;
    @Getter protected Plan plan;
    @Getter @Setter protected boolean allowSellOnly = true;

    public static BaseStrategy getStrategy(PortfolioManager portfolioManager, IBWrapper ibWrapper, Portfolio portfolio) {
        if (EasyQuitterStrategy.NAME.equals(portfolio.getStrategyName())) {
            return new EasyQuitterStrategy(ibWrapper, portfolio);
        }
        if (LinearRegressionStrategy.NAME.equals(portfolio.getStrategyName())) {
            return new LinearRegressionStrategy(portfolioManager, new Random().nextInt(1000));
        }
        return new SimpleRebalanceStrategyEx(ibWrapper, portfolio);
    }

    public void close() {
    }
    
    public boolean shouldRun() {
        return true;
    }

    public Plan runStrategy() throws InvalidOrderQuantityException, RunnableException, OrderIdException,
            HasOpenOrderException, UnsupportedOrderActionException, InsufficientCashException, MarketIsClosedException,
            InvalidOrderSizeException, NoPortfolioException, InvalidOrderTypeException {
        ordersPlacedCount = 0;
        RunState runState = portfolio.getRunState();
        String strategyName = portfolio.getStrategyName() != null
            ? portfolio.getStrategyName()
            : this.getClass().getSimpleName();
        RunReport.info("Running strategy " + strategyName
            + " on " + portfolio.getName()
            + ", account: " + portfolio.getAccountName());
        RunReport.info("Cycle day: " + runState.cycleDay() + " date: " + runState.getProcessingDateTime());

        if (portfolio.shouldValidateTradingHours()) {
            TradingHours.validateTradingHours(runState.getProcessingDateTime());
        }

        if (isDueByDate() || this.shouldRun()) {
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

    public boolean isDueByDate() {
        boolean dueByDate = portfolio.getRunState().isDueByDate();
        if (dueByDate) {
            this.portfolio.addReason("Was due by date");
            this.portfolio.neededUpdate(true);
        }
        return dueByDate;
    }

    public abstract Plan createTradingPlan(boolean dueByDate) throws Exception;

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
        portfolio.getRunState().updateRebalanceDate();
        portfolio.printBasics(Level.DEBUG);
    }

    public void clearFiles() {

    }
}