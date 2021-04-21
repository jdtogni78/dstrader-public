package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Contract;
import com.ib.client.Order;
import com.ib.client.OrderState;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class SimpleRebalanceStrategy {

    public static SimpleRebalanceStrategy main;
    private final Portfolio portfolio;
    private boolean m_haveOpenOrders = false;
    private boolean openOrdersEnded;
    private List<Order> openOrders = new ArrayList<>();
    private OrderExecutor executor;

    static Logger log = Logger.getLogger("AdjustmentManager");
    private int ordersPlacedCount;

    public SimpleRebalanceStrategy(Portfolio portfolio) {
        this(portfolio, new IBOrderExecutor(portfolio));
    }

    public SimpleRebalanceStrategy(Portfolio portfolio, OrderExecutor executor) {
        this.portfolio = portfolio;
        this.executor = executor;
        main = this;
    }

    public void runStrategy() throws Exception {
        ordersPlacedCount = 0;
        if (portfolio.needsUpdate()) {
            portfolio.printBasics(Level.DEBUG);
            List<StockOrder> orders = createRebalancePlan();
            executePlan(orders);
        } else {
            log.debug("AM run SKIP");
        }
    }

    public List<StockOrder> createRebalancePlan() {
        double totalMarketValue = portfolio.updateTotalMarketValue();
        List<StockOrder> orders = new ArrayList<>();
        for (StockInfo stockInfo : portfolio.getStocks()) {
            Order order = stockInfo.rebalance(totalMarketValue);
            if (order != null) {
                orders.add(new StockOrder(stockInfo, order));
            }
        }
        log.info(jsonPlan(orders));
        return orders;
    }

    public void executePlan(List<StockOrder> orders) throws Exception {
        if (hasOpenOrders()) {
            throw new Exception("Refusing to issue more orders with other orders open");
        }
        double cashRequired = calculateCashRequired(orders);
        boolean sellOnly = portfolio.getAvailableCash() < cashRequired;
        if (sellOnly) {
            log.warn("Not enough cash available " + portfolio.getAvailableCash() + ", needed " + cashRequired);
            log.warn("Only execute SELL");
        }

        for (StockOrder so : orders) {
            if (sellOnly && so.order.action().toString().equals("BUY")) {
                continue;
            }
            executor.canPlaceOrder(so);
        }

        for (StockOrder so : orders) {
            if (sellOnly && so.order.action().toString().equals("BUY")) {
                continue;
            }

            so.started = true;
            executor.placeOrder(so);
            this.ordersPlacedCount++;
        }
        portfolio.updateTotalMarketValue();
        portfolio.setLastRebalance(portfolio.getProcessingDate());
        portfolio.printBasics(Level.INFO);
    }

    public double calculateCashRequired(List<StockOrder> orders) {
        double cashRequired = 0;
        for (StockOrder so : orders) {
            if (so.order.action().toString().equals("BUY")) {
                cashRequired += so.stockInfo.getPrice() * so.order.totalQuantity();
            }
        }
        return cashRequired;
    }

    public void orderStatus(int orderId, String status, double filled, double remaining,
                            double avgFillPrice, int permId, int parentId, double lastFillPrice,
                            int clientId, String whyHeld, double mktCapPrice) {
        log.debug("orderStatus orderId = " + orderId + ", status = " + status + ", filled = " + filled + ", remaining = " + remaining + ", avgFillPrice = " + avgFillPrice + ", permId = " + permId + ", parentId = " + parentId + ", lastFillPrice = " + lastFillPrice + ", clientId = " + clientId + ", whyHeld = " + whyHeld + ", mktCapPrice = " + mktCapPrice);

        String[] closedStatuses = {"ApiCancelled", "Cancelled", "Filled"};
        List<String> statuses = Arrays.asList(closedStatuses);
        m_haveOpenOrders |= !statuses.contains(status);

        Order order = new Order();
        order.orderId(orderId);
        order.filledQuantity(filled);
        order.permId(permId);
        order.parentId(parentId);
        order.clientId(clientId);

        order.activeStartTime(status);
        order.auxPrice(avgFillPrice);
        order.adjustedStopPrice(lastFillPrice);
        order.ocaGroup(whyHeld);
        order.adjustedStopLimitPrice(mktCapPrice);
        openOrders.add(order);
    }

    public List<Order> getOpenOrders() {
        return openOrders;
    }

    public boolean hasOpenOrders() {
        return m_haveOpenOrders;
    }

    public void updateOpenOrders() throws Exception {
        openOrdersEnded = false;
        openOrders.clear();
        PortfolioUtils.waitAndRetry(() -> (openOrdersEnded), () -> {
            SimpleWrapper.mainClient().reqAllOpenOrders();});
        if (openOrdersEnded) {
            return;
        }

        throw new Exception("haveOpenOrders");
    }

    public void openOrderEnd() {
        openOrdersEnded = true;
    }

    public void openOrder(int orderId, Contract contract, Order order, OrderState orderState) {
        log.debug("openOrder orderId = " + orderId + ", contract = " + contract + ", order = " + order + ", orderState = " + orderState);
    }

    public String jsonPlan(List<StockOrder> orders) {
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        List<String> obj = orders.stream().map(so ->
                so.stockInfo.getSymbol() + " " +
                        so.order.action() + " " +
                        so.order.orderType() + " " +
                        so.order.totalQuantity() + " " +
                        so.order.totalQuantity()*so.stockInfo.getPrice()
        )
                .collect(Collectors.toList());
        return gson.toJson(obj);
    }

    public String jsonOpenOrders() {
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        return gson.toJson(openOrders);
    }

    public void setExecutor(SimulatedOrderExecutor executor) {
        this.executor = executor;
    }

    public int getOrdersPlacedCount() {
        return ordersPlacedCount;
    }
}
