package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.HasOpenOrderException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.OrderUpdate;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class OrderStatusController {
    static Logger log = LogManager.getLogger("OrderStatusController");

    private boolean openOrdersEnded;
    private final List<OrderUpdate> orderUpdates = new ArrayList<>();
    private int orderExecutionTimeout = 5*60*1000;
    private final IBWrapper ibWrapper;

    // Track orders that were actually placed (to detect silent rejections)
    private final Map<Integer, PlacedOrderInfo> placedOrders = new HashMap<>();

    /**
     * Information about an order that was placed with TWS.
     * Used to detect silent rejections (orders with no status updates).
     */
    public static class PlacedOrderInfo {
        public final int orderId;
        public final String symbol;
        public final Types.SecType secType;
        public final String exchange;
        public final Instant placedAt;

        public PlacedOrderInfo(int orderId, String symbol, Types.SecType secType, String exchange) {
            this.orderId = orderId;
            this.symbol = symbol;
            this.secType = secType;
            this.exchange = exchange;
            this.placedAt = Instant.now();
        }

        public int getOrderId() { return orderId; }
        public String getSymbol() { return symbol; }
        public Types.SecType getSecType() { return secType; }
        public String getExchange() { return exchange; }
        public Instant getPlacedAt() { return placedAt; }
    }

    public OrderStatusController(IBWrapper ibWrapper) {
        this.ibWrapper = ibWrapper;
    }

    public void setOrderExecutionTimeout(int orderExecutionTimeout) {
        this.orderExecutionTimeout = orderExecutionTimeout;
    }

    public void orderStatus(int orderId, String status, double filled, double remaining,
                            double avgFillPrice, int permId, int parentId, double lastFillPrice,
                            int clientId, String whyHeld, double mktCapPrice) {
        log.debug("OrderStatus. Id: "+orderId+", Status: "+status+", Filled"+filled+", Remaining: "+remaining
                +", AvgFillPrice: "+avgFillPrice+", PermId: "+permId+", ParentId: "+parentId+", LastFillPrice: "+lastFillPrice+
                ", ClientId: "+clientId+", WhyHeld: "+whyHeld+", MktCapPrice: "+mktCapPrice);

        OrderUpdate orderUpdate = new OrderUpdate();
        orderUpdate.setOrderId(orderId);
        orderUpdate.setStatus(OrderStatus.get(status));
        orderUpdate.setFilled(filled);
        orderUpdate.setRemaining(remaining);

        orderUpdate.setPermId(permId);
        orderUpdate.setParentId(parentId);
        orderUpdate.setClientId(clientId);
        orderUpdate.setAvgFillPrice(avgFillPrice);
        orderUpdate.setLastFillPrice(lastFillPrice);
        orderUpdate.setWhyHeld(whyHeld);
        orderUpdate.setMktCapPrice(mktCapPrice);
        addOrderUpdate(orderUpdate);
    }

    public void addOrderUpdate(OrderUpdate orderUpdate) {
        OrderUpdate match = null;
        for (OrderUpdate ou : orderUpdates) {
            if (ou.getOrderId() == orderUpdate.getOrderId()) {
                String a = PortfolioUtils.jsonString(ou);
                String b = PortfolioUtils.jsonString(orderUpdate);
                if (a.equals(b)) {
                    match = ou;
                    break;
                }
            }
        }
        // if new, not matched or last is not match
        if (match == null) {
            orderUpdates.add(orderUpdate);
        }
    }

    public List<OrderUpdate> getOrderUpdates() {
        return orderUpdates;
    }

    public List<OrderUpdate> allOrders() {
        return orderUpdates;
    }

    public List<OrderUpdate> openOrders(StockInfo stockInfo, Types.Action action) {
        return orderUpdates.stream()
                .filter(orderUpdate ->
                        stockInfo.getSymbol().equals(orderUpdate.getSymbol())
//                        && orderUpdate.getOrderType().equals(orderType)
                        && orderUpdate.getAction().equals(action))
                .filter(OrderUpdate::isOpen)
                .collect(Collectors.toList());
    }

    public boolean hasOpenOrders() {
        return orderUpdates.stream()
                .anyMatch(OrderUpdate::isOpen);
    }

    public void updateOpenOrders() throws HasOpenOrderException, RunnableException {
        RunReport.info("updateOpenOrders");
        openOrdersEnded = false;
        orderUpdates.clear();
        PortfolioUtils.waitAndRetry(ibWrapper, () -> (openOrdersEnded), () -> {
            ibWrapper.validateConnection();
            ibWrapper.mainClient().reqAllOpenOrders();}
        );

        if (openOrdersEnded) {
            RunReport.info("updateOpenOrders ended");
            RunReport.info("updateOpenOrders hasOpenOrders? " + hasOpenOrders());
            reportOpenOrders();
            return;
        }

        RunReport.loggedError("updateOpenOrders haveOpenOrders");
        throw new HasOpenOrderException("haveOpenOrders");
    }

    private void reportOpenOrders() {
        RunReport.info("OPEN ORDERS REPORT");
        orderUpdates.forEach(orderUpdate -> RunReport.info(PortfolioUtils.jsonString(orderUpdate)));
    }

    public void openOrderEnd() {
        openOrdersEnded = true;
    }

    public void openOrder(int orderId, Contract contract, Order order, OrderStatus status) {
        openOrder(orderId, contract, order, (OrderState)null).setStatus(status);
    }

    public OrderUpdate openOrder(int orderId, Contract contract, Order order, OrderState orderState) {
        OrderUpdate orderUpdate = new OrderUpdate();
        orderUpdate.setOrderId(orderId);

        if (orderState != null) {
            log.debug(EWrapperMsgGenerator.openOrder(orderId, contract, order, orderState));
            orderUpdate.setStatus(orderState.status());
        }

        orderUpdate.setParentId(order.parentId());
        orderUpdate.setClientId(order.clientId());
        orderUpdate.setOrderType(order.orderType());
        orderUpdate.setAction(order.action());

        orderUpdate.setSymbol(contract.symbol());

        addOrderUpdate(orderUpdate);
        return orderUpdate;
    }

//    [Thread-3] DEBUG IBWrapper  - orderStatus
//    OrderStatus. Id: 4, Status: PreSubmitted, Filled0.0, Remaining: 1.0, AvgFillPrice: 0.0, PermId: 799559793, ParentId: 0, LastFillPrice: 0.0, ClientId: 1, WhyHeld: null, MktCapPrice: 0.0
//[Thread-3] DEBUG IBWrapper  - openOrder
//    open order: orderId=4 action=BUY quantity=1.0 conid=756733 symbol=SPY secType=STK exchange=SMART currency=USD localSymbol=SPY tradingClass=SPY type=MKT lmtPrice=0.0 auxPrice=0.0
//    TIF=DAY origin=0 clientId=1 parentId=0 permId=799559793 discretionaryAmt=0.0 triggerMethod=0 ocaType=3 account=DU0000001 clearingIntent=IB dontUseAutoPriceForHedge parentPermId=0 status=PreSubmitted
    public boolean waitForPlanOrderStatus(Plan plan, OrderStatus os) {
        return waitForPlanOrderStatus(plan, new Object[]{os});
    }

    public boolean waitForPlanOrderStatus(Plan plan, Object[] os) {
        BooleanSupplier end = () -> allOrdersHaveStatus(plan, os);
        PortfolioUtils.waitResponse(end, orderExecutionTimeout);

        plan.getOrders().forEach(stockOrder ->
                getAllUpdates(stockOrder.order.orderId())
                        .forEach(stockOrder::addUpdate));
        if (!end.getAsBoolean()) {
            report(plan);
            RunReport.loggedError("Not all orders are filled");
            return false;
        }
        return true;
    }

    public boolean waitForOrderStatus(StockOrder stockOrder, OrderStatus orderStatus) throws RunnableException, HasOpenOrderException {
        int retry=2;
        BooleanSupplier end = () -> orderHasStatus(stockOrder.order.orderId(), orderStatus);

        while (retry-- > 0 && !end.getAsBoolean()) {
            updateOpenOrders();
            PortfolioUtils.waitResponse(end, orderExecutionTimeout);
        }
        if (!end.getAsBoolean()) {
            log.debug(logOrderUpdates(stockOrder.order.orderId()));
            return false;
        }
        return true;
    }

    private boolean allOrdersHaveStatus(Plan plan, Object[] statuses) {
        boolean allFilled = true;
        for (StockOrder stockOrder : plan.getOrders()) {
            boolean any = false;
            for (Object status : statuses) {
                any |= orderHasStatus(stockOrder.order.orderId(), (OrderStatus)status);
            }
            allFilled &= any;
        }
        return allFilled;
    }

    private boolean orderHasStatus(int orderId, OrderStatus status) {
        for (OrderUpdate orderUpdate : orderUpdates) {
            if (orderUpdate.getOrderId() == orderId && orderUpdate.getStatus() == status) {
                return true;
            }
        }
        return false;
    }

    public void reset() {
        orderUpdates.clear();
    }

    public void report(Plan plan) {
        RunReport.info("### Order Status Report");
        if (plan != null) {
            for (StockOrder stockOrder : plan.getOrders()) {
                int orderId = stockOrder.order.orderId();
                String statuses = getAllStatuses(orderId)
                        .map(String::valueOf)
                        .collect(Collectors.joining(","));
                RunReport.info(stockOrder.stockInfo.getSymbol() + " Statuses: " + statuses);
                log.debug("** " + stockOrder.stockInfo.getSymbol() + ": " + logOrderUpdates(orderId));
            }
        } else {
            log.debug("NO PLAN");
        }

        // Check for orders with no status updates (silent rejections)
        reportOrdersWithNoStatus();
    }

    private String logOrderUpdates(int orderId) {
        return getAllUpdates(orderId)
                .map(PortfolioUtils::jsonString)
                .collect(Collectors.joining(System.lineSeparator()));
    }

    public String logAllOrderUpdates() {
        return orderUpdates.stream()
                .map(PortfolioUtils::jsonString)
                .collect(Collectors.joining(System.lineSeparator()));
    }

    private Stream<OrderStatus> getAllStatuses(int orderId) {
        return orderUpdates.stream()
                .filter(orderUpdate -> (orderUpdate.getOrderId() == orderId))
                .map(OrderUpdate::getStatus);
    }
    private Stream<OrderUpdate> getAllUpdates(int orderId) {
        return orderUpdates.stream()
                .filter(orderUpdate -> (orderUpdate.getOrderId() == orderId));
    }

    public void removeOrderUpdate(int orderId) {
        orderUpdates.removeAll(
                orderUpdates.stream()
                .filter(orderUpdate -> orderUpdate.getOrderId() == orderId)
                .collect(Collectors.toList())
            );
    }

    /**
     * Register an order that was placed with TWS.
     * This allows us to detect silent rejections (orders that never receive status updates).
     *
     * @param orderId Order ID from TWS
     * @param symbol Symbol (e.g., BTC, ETH, SPY)
     * @param secType Security type (CRYPTO, STK, etc.)
     * @param exchange Exchange name (PAXOS, SMART, etc.)
     */
    public void registerPlacedOrder(int orderId, String symbol, Types.SecType secType, String exchange) {
        placedOrders.put(orderId, new PlacedOrderInfo(orderId, symbol, secType, exchange));
        log.info("📝 Registered placed order: " + orderId + " " + symbol +
                " (" + secType + " @ " + exchange + ")");
    }

    /**
     * Get list of orders that were placed but never received any status updates.
     * This detects silent rejections.
     *
     * @return List of orders with no status updates
     */
    public List<PlacedOrderInfo> getOrdersWithNoStatus() {
        return placedOrders.values().stream()
            .filter(po -> !hasAnyStatusUpdate(po.orderId))
            .collect(Collectors.toList());
    }

    /**
     * Check if an order has received any status updates.
     *
     * @param orderId Order ID to check
     * @return true if order has at least one status update
     */
    private boolean hasAnyStatusUpdate(int orderId) {
        return orderUpdates.stream()
            .anyMatch(ou -> ou.getOrderId() == orderId);
    }

    /**
     * Report on orders that were placed but received no status updates.
     * This indicates silent rejections - a critical issue that needs immediate attention.
     */
    public void reportOrdersWithNoStatus() {
        List<PlacedOrderInfo> noStatus = getOrdersWithNoStatus();
        if (noStatus.isEmpty()) {
            return; // All good
        }

        RunReport.loggedError("=".repeat(70));
        RunReport.loggedError("❌ CRITICAL: Orders placed but NO status updates received!");
        RunReport.loggedError("=".repeat(70));

        for (PlacedOrderInfo po : noStatus) {
            RunReport.loggedError(String.format(
                "Order %d: %s (%s @ %s) - Placed: %s - ⚠️ NO STATUS",
                po.orderId,
                po.symbol,
                po.secType,
                po.exchange,
                po.placedAt
            ));
        }

        // Check for common misconfigurations
        boolean hasSmartCrypto = noStatus.stream()
            .anyMatch(po -> "SMART".equals(po.exchange) && po.secType == Types.SecType.CRYPTO);

        if (hasSmartCrypto) {
            RunReport.loggedError("");
            RunReport.loggedError("💡 LIKELY CAUSE: Crypto orders on SMART exchange");
            RunReport.loggedError("   Crypto must use PAXOS or ZEROHASH, not SMART routing");
            RunReport.loggedError("   FIX: Change StockInfo.CryptoContract() to use exchange='PAXOS'");
        }

        RunReport.loggedError("=".repeat(70));
    }
}
