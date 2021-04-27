package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Order;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;

public class SimpleRebalanceStrategy {

    static Logger log = Logger.getLogger("AdjustmentManager");

    private final Portfolio portfolio;
    private final OrderStatusController orderStatusController;
    private OrderExecutor executor;

    private int ordersPlacedCount;
    private Plan plan;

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
            Order order = stockInfo.rebalance(totalMarketValue);
            if (order != null) {
                plan.add(new StockOrder(stockInfo, order));
            }
        }
        log.info(plan.json());
        return plan;
    }

    public Plan runStrategy() throws Exception {
        ordersPlacedCount = 0;
        log.debug("Cycle day: " + portfolio.cycleDay());
        RunReport.log.info("Cycle day: " + portfolio.cycleDay());
        if (portfolio.needsUpdate()) {
            portfolio.printBasics(Level.DEBUG);

            createRebalancePlan();
            plan.reportPlan();
            OrderStatusController.getMain().reset();
            executePlan(plan);
        } else {
            log.debug("AM run SKIP");
        }
        return plan;
    }

    public void executePlan(Plan plan) throws Exception {
        if (orderStatusController.hasOpenOrders()) {
            RunReport.log.error("Refusing to issue more orders with other orders open");
            throw new Exception("Refusing to issue more orders with other orders open");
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
        portfolio.setLastRebalance(portfolio.getProcessingDate());
        portfolio.printBasics(Level.DEBUG);
    }


    public void setExecutor(SimulatedOrderExecutor executor) {
        this.executor = executor;
    }

    public int getOrdersPlacedCount() {
        return ordersPlacedCount;
    }
}
