package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.history.Simulator;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.ib.client.Order;
import com.ib.client.Types;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import twslaunch.jtscomponents.O;

import java.util.List;
import java.util.stream.Collectors;

public class EasyQuitterStrategy extends BaseStrategy {
    static Logger log = LogManager.getLogger("EasyQuitterStrategy");
    public static final String NAME = "EasyQuitter";

    public EasyQuitterStrategy(IBWrapper ibWrapper, Portfolio portfolio) {
        setPortfolio(portfolio);
        this.executor = new IBOrderExecutor(ibWrapper);
        this.orderStatusController = ibWrapper.getOrderStatusController();
    }

    public Plan createTradingPlan(boolean dueByDate) throws NoPortfolioException {
        plan = new Plan();
        double availableCash = portfolio.getCashAvailableForTrades();
        double totalMktValue = portfolio.updateTotalMarketValue();
        double maxTrade = portfolio.getMaxSingleOrder() * totalMktValue - 1.00;

        for (StockInfo stockInfo : portfolio.getStocks()) {
            double current = stockInfo.getCurrentShare();
            double target = stockInfo.getTargetShare();

            List<OrderUpdate> otherBuy = orderStatusController.openOrders(stockInfo, Types.Action.BUY);
            List<OrderUpdate> otherSell = orderStatusController.openOrders(stockInfo, Types.Action.SELL);
            boolean noOtherBuy = otherBuy.isEmpty();
            boolean noOtherSell = otherSell.isEmpty();

            boolean buyCondition = target > current && // do we want to buy?
                    availableCash > 0; // do we have money to buy?
            boolean sellCondition = current > 0;

            double dollarAmount;
            if (buyCondition && noOtherBuy) {
                double targetValueDelta = (target - current) * totalMktValue;
                dollarAmount = Math.min(maxTrade, targetValueDelta);
                dollarAmount = Math.min(availableCash, dollarAmount);
                Order order = createOrder(stockInfo, targetValueDelta, dollarAmount);
                if (order != null) {
                    plan.add(new StockOrder(stockInfo, order));
                }
            }
            if (sellCondition && noOtherSell) {
                double currentMktValue = current * totalMktValue;
                dollarAmount = Math.max(-maxTrade, -currentMktValue);
                Order order = createOrder(stockInfo, 0, dollarAmount);
                if (order != null) {
                    plan.add(new StockOrder(stockInfo, order));
                }
            }
        }
        log.info(plan.json());
        return plan;
    }

    public Order createOrder(StockInfo stockInfo, double targetValue, double dollarAmount) {
        if (!OrderUtils.shouldOrder(stockInfo, targetValue, dollarAmount)) {
            return null;
        } else {
            return OrderUtils.createTrailingStopOrder(stockInfo, dollarAmount);
        }
    }

    public void executePlan(Plan plan) throws HasOpenOrderException, UnsupportedOrderActionException,
            InvalidOrderQuantityException, InsufficientCashException, RunnableException, OrderIdException,
            InvalidOrderSizeException, InvalidOrderTypeException {
        plan.validate();

        super.executePlan(plan);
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

    public Plan runStrategy() throws InvalidOrderQuantityException, RunnableException, OrderIdException,
            HasOpenOrderException, UnsupportedOrderActionException, InsufficientCashException, MarketIsClosedException,
            InvalidOrderSizeException, NoPortfolioException, InvalidOrderTypeException {
        ordersPlacedCount = 0;
        RunState runState = portfolio.getRunState();
        RunReport.log.info("Cycle day: " + runState.cycleDay() + " date: " + runState.getProcessingDateTime());

        if (portfolio.shouldValidateTradingHours()) {
            TradingHours.validateTradingHours(runState.getProcessingDateTime());
        }

        try {
            portfolio.printBasics(Level.DEBUG);
            if (portfolio.getRunState().isDueByDate()) {
                log.info("Reset all orders");
                executor.cancelAllOrders(orderStatusController.allOrders().stream()
                        .map(OrderUpdate::getOrderId)
                        .collect(Collectors.toList()));
                orderStatusController.reset();
            }

            createTradingPlan(runState.isDueByDate());

            if (plan.getOrders().size() > 0) {
                plan.reportPlan();
                executor.setOrderIds(plan);
                executor.resetOrderStatus();
                executePlan(plan);
            } else {
                log.debug("AM run SKIP");
            }
        } catch (Exception e) {
            e.printStackTrace();
            log.error("Error running strategy", e);
        }
        return plan;
    }
}
