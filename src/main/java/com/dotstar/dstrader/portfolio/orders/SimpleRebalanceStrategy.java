package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.ib.client.Order;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class SimpleRebalanceStrategy {

    static Logger log = LogManager.getLogger("AdjustmentManager");

    private final Portfolio portfolio;
    private final OrderStatusController orderStatusController;
    private OrderExecutor executor;

    private int ordersPlacedCount;
    private Plan plan;
    private int fillTimeout = 10*60*1000;

    public SimpleRebalanceStrategy(Portfolio portfolio) {
        this(portfolio, new IBOrderExecutor());
    }

    public SimpleRebalanceStrategy(Portfolio portfolio, OrderExecutor executor) {
        this.portfolio = portfolio;
        this.executor = executor;
        this.orderStatusController = OrderStatusController.getMain();
    }

    public Plan getPlan() {
        return plan;
    }

    public Plan createRebalancePlan() {
        plan = new Plan();
        double totalMarketValue = portfolio.updateTotalMarketValue();
        for (StockInfo stockInfo : portfolio.getStocks()) {
            Order order = SimpleRebalancingStock.rebalance(stockInfo, totalMarketValue);
            if (order != null) {
                plan.add(new StockOrder(stockInfo, order));
            }
        }
        log.info(plan.json());
        return plan;
    }

    public Plan runStrategy() throws InvalidOrderQuantityException, RunnableException, OrderIdException,
            HasOpenOrderException, InvalidOrderActionException, InsufficientCashException, MarketIsClosedException {
        ordersPlacedCount = 0;
        RunState runState = portfolio.getRunState();
        RunReport.log.info("Cycle day: " + runState.cycleDay());

        if (portfolio.shouldValidateTradingHours()) {
            TradingHours.validateTradingHours(runState.getProcessingDateTime());
        }

        if (portfolio.needsUpdate()) {
            portfolio.printBasics(Level.DEBUG);

            createRebalancePlan();
            plan.reportPlan();
            OrderStatusController.getMain().reset();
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
            InvalidOrderQuantityException, InsufficientCashException, RunnableException, OrderIdException {

        if (orderStatusController.hasOpenOrders()) {
            RunReport.log.error("Refusing to issue more orders with other orders open");
            throw new HasOpenOrderException("Refusing to issue more orders with other orders open");
        }
        double cashRequired = plan.calculateCashRequired();
        boolean sellOnly = portfolio.getAvailableCash() < cashRequired;
        if (sellOnly) {
            RunReport.log.warn("ONLY SELL: Not enough cash available " + portfolio.getAvailableCash() + ", needed " + cashRequired);
            log.warn("Not enough cash available " + portfolio.getAvailableCash() + ", needed " + cashRequired);
            log.warn("Only execute SELL");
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

    public void fillOrCancel(Plan plan) throws HasOpenOrderException, RunnableException {
        OrderStatusController.getMain().updateOpenOrders();

        // wait 10 min to fill market orders, than cancel orders that should fill immediately (stocks)
        // funds are not going to be cancelled initially, but if we cancel any stock order, will cancel all orders
        boolean filled = OrderStatusController.getMain().waitForPlanToFillOrders(plan);
        if (!filled) {
            log.error("Cancelling unfilled orders that also timed out");
            RunReport.log.error("Cancelling unfilled orders that also timed out");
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
