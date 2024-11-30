package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.history.Simulator;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.ib.client.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static com.dotstar.dstrader.portfolio.history.PriceCache.PriceType.*;

public class SimulatedOrderExecutor extends OrderExecutor {
    static final Logger log = LogManager.getLogger("SimulatedOrderExecutor");
    private final Simulator simulator;
    private final PriceCache priceCache;
    private final Portfolio portfolio;
    private final OrderStatusController orderStatusController;

    public SimulatedOrderExecutor(Portfolio portfolio, Simulator simulator, PriceCache priceCache, OrderStatusController orderStatusController) {
        this.portfolio = portfolio;
        this.simulator = simulator;
        this.priceCache = priceCache;
        this.orderStatusController = orderStatusController;
    }

    public void placeOrder(StockOrder so, double cashAvailable) throws RunnableException, OrderIdException, UnsupportedOrderActionException,
            InsufficientCashException, InvalidOrderTypeException, CannotCreateStockInfo {
        super.placeOrder(so, cashAvailable);

        OrderType type = so.order.orderType();
        switch (type) {
            case MKT -> executeMarketOrder(so, cashAvailable);
            case TRAIL -> executeTrailOrder(so, cashAvailable);
            default -> throw new InvalidOrderTypeException(so.order);
        }
    }

    private void executeTrailOrder(StockOrder so, double cashAvailable) throws CannotCreateStockInfo {
        if (simulator.hasOrder(so)) {

        } else {
            simulator.addOrder(so);
            Contract contract = so.stockInfo.getContract();
            orderStatusController.openOrder(so.order.orderId(), contract, so.order, OrderStatus.Submitted);
//            orderStatusController.orderStatus(orderId++, OrderStatus.Submitted.toString(),
//                    0.0, so.order.totalQuantity().value().doubleValue(),
//                    0.0, 0, 0, 0.0,0, "", 0.0);
        }
    }

    private int getActionMultiplier(StockOrder so) throws UnsupportedOrderActionException {
        int sell;
        Types.Action action = so.order.action();

        if (action.equals(Types.Action.BUY)) {
            sell = -1;
        } else if (action.equals(Types.Action.SELL)) {
            sell = 1;
        } else {
            throw new UnsupportedOrderActionException(so.order); // TODO Duplicate
        }
        return sell;
    }

    private void executeMarketOrder(StockOrder so, double cashAvailable) throws InsufficientCashException, UnsupportedOrderActionException {
        StockInfo stockInfo = so.stockInfo;
        int sell = getActionMultiplier(so);
        double quantity = -sell * so.getQuantity();
        double cost = sell * so.getAbsCost();
        String action = so.order.getAction();

        log.debug("placeOrder" +
                " date = " + portfolio.getRunState().getProcessingDateTimeString() +
                " action = " + action +
                " symbol = " + stockInfo.getSymbol() +
                " position = " + stockInfo.getPosition() +
                " price = " + so.stockInfo.getPrice() +
                " cost = " + cost +
                " quantity = " + quantity);
        if (cashAvailable + cost >= 0) {
            portfolio.setCashValue(portfolio.getCashValue() + cost);
            stockInfo.setPosition(stockInfo.getPosition() + quantity);
        } else {
            throw new InsufficientCashException("Order will violate cash reserve"); // TODO Duplicate
        }
    }

    @Override
    public void cancelOrderById(Integer orderId) {
        super.cancelOrderById(orderId);
        simulator.removeOrderById(orderId);
    }

    static int simOrder = 1000;
    @Override
    public void setOrderIds(Plan plan) {
        plan.getOrders().forEach(stockOrder -> stockOrder.order.orderId(simOrder++));
    }

    public boolean shouldExecutePendingOrder(LocalDateTime lastDay, LocalDateTime today, StockOrder stockOrder) {
        Order order = stockOrder.order;
        if (order.orderType().equals(OrderType.TRAIL)) {
            if (shouldTriggerTrailOrder(stockOrder, lastDay, today)) {
                return true;
            }
        }
        return false;
    }

    private void triggerTrailOrder(StockOrder stockOrder) throws InsufficientCashException, InvalidOrderTypeException,
            RunnableException, OrderIdException, UnsupportedOrderActionException, CannotCreateStockInfo {
        placeOrder(createTrailingTriggeredOrder(stockOrder), 10000.0);
        orderStatusController.removeOrderUpdate(stockOrder.order.orderId());
    }

    @NotNull
    public StockOrder createTrailingTriggeredOrder(StockOrder stockOrder) {
        double quantity = stockOrder.order.totalQuantity().value().doubleValue();
        double price = stockOrder.stockInfo.getPrice();
//        double m = stockOrder.order.action() == Types.Action.BUY? 1 : -1;
        double dollarAmount = quantity * price;
        if (OrderUtils.isBuy(stockOrder.order) && dollarAmount > portfolio.getCashAvailableForTrades()) {
            log.warn("Order reduced to not violate cash reserve");
            dollarAmount = portfolio.getCashAvailableForTrades();
        }
        if (stockOrder.order.action() == Types.Action.SELL && dollarAmount > 0) {
            dollarAmount *= -1.0;
        }
        Order mktOrder = OrderUtils.createMarketOrder(stockOrder.stockInfo, dollarAmount);
        StockOrder mktSO = new StockOrder(stockOrder.stockInfo, mktOrder);
        return mktSO;
    }

    public boolean shouldTriggerTrailOrder(StockOrder stockOrder, LocalDateTime lastDay, LocalDateTime today) {
        boolean shouldTrigger = false;
        Order order = stockOrder.order;
        String symbol = stockOrder.stockInfo.getSymbol();
        double trail = order.trailingPercent();

        double ydayStopAdjustPrice, ydayTriggerPrice2;
        double tdayStopAdjustPrice, tdayTriggerPrice2;

        // I dont know the exact shape, so we will make assumptions
        double factor;
        boolean isBuy = OrderUtils.isBuy(order);
        if (isBuy) {
            factor = 1 + trail;
            ydayStopAdjustPrice = priceCache.get(lastDay, symbol, PRICE_LOW);
            tdayStopAdjustPrice = priceCache.get(today, symbol, PRICE_LOW);
            ydayTriggerPrice2 = priceCache.get(lastDay, symbol, PRICE_HIGH);
            tdayTriggerPrice2 = priceCache.get(today, symbol, PRICE_HIGH);
        } else {
            factor = 1 - trail;
            ydayStopAdjustPrice = priceCache.get(lastDay, symbol, PRICE_HIGH);
            tdayStopAdjustPrice = priceCache.get(today, symbol, PRICE_HIGH);
            ydayTriggerPrice2 = priceCache.get(lastDay, symbol, PRICE_LOW);
            tdayTriggerPrice2 = priceCache.get(today, symbol, PRICE_LOW);
        }
        log.debug("lastDay " + lastDay +
                " LOW="    +  priceCache.get(lastDay, symbol, PRICE_LOW) +
                " | HIGH="  +  priceCache.get(lastDay, symbol, PRICE_HIGH) +
                " | price="  +  priceCache.get(lastDay, symbol) +
                " | " + today + " LOW="     +  priceCache.get(today, symbol, PRICE_LOW) +
                " | HIGH="     +  priceCache.get(today, symbol, PRICE_HIGH) +
                " | price="    +  priceCache.get(today, symbol));
        double ydayTriggerPrice1 = priceCache.get(lastDay, symbol, PRICE_CLOSE);
        double tdayTriggerPrice1 = stockOrder.stockInfo.getPrice();
        double tdayTriggerPrice3 = priceCache.get(today, symbol, PRICE_OPEN);

        // for prev
        shouldTrigger = checkTrailStop(order, symbol, factor, ydayStopAdjustPrice,
                ydayTriggerPrice1, ydayTriggerPrice2, ydayTriggerPrice2);
        if (!shouldTrigger) {
            // for now
            shouldTrigger = checkTrailStop(order, symbol, factor, tdayStopAdjustPrice,
                    tdayTriggerPrice1, tdayTriggerPrice2, tdayTriggerPrice3);
        }
        log.debug("shouldTriggerTrailOrder " +
                "symbol = " + symbol + ", lastDay = " + lastDay + ", today = " + today
                + " >> " + (shouldTrigger?"true":"false"));

        return shouldTrigger;
    }

    public boolean checkTrailStop(Order order, String symbol, double factor,
                double stopAdjustPrice,
                double triggerPrice1, double triggerPrice2, double triggerPrice3) {
        boolean isBuy = OrderUtils.isBuy(order);
        boolean isSell = !isBuy;

        double prevStopPrice = order.trailStopPrice();
        double stopPrice = OrderUtils.getStopPrice(order, prevStopPrice, stopAdjustPrice, factor);
        order.trailStopPrice(stopPrice);

        // if I consider min first (sell), it will tend to not sell - lets warn if disagree
        Double maxPrice = Collections.max(Arrays.asList(triggerPrice1, triggerPrice2, triggerPrice3));
        Double minPrice = Collections.min(Arrays.asList(triggerPrice1, triggerPrice2, triggerPrice3));
        boolean shouldTrigger2 =
                (isBuy && maxPrice >= stopPrice) ||
                (isSell && maxPrice <= stopPrice);

        // if I consider max first (sell), and increase stop, it will tend to sell
        order.trailStopPrice(stopPrice);
        // could be min Price
        boolean shouldTrigger =
                (isBuy && maxPrice >= stopPrice) ||
                (isSell && minPrice <= stopPrice);

        if (shouldTrigger != shouldTrigger2) {
            log.warn("SHOULD TRIGGER {} disagrees with method2 {}", shouldTrigger, shouldTrigger2);
        }
        log.debug("checkTrailStop "
                + "symbol = " + symbol + ", factor = " + factor + ", prevStopPrice = " + prevStopPrice + ", stopPrice = " + stopPrice
                + ", \n   stopAdjustPrice = " + stopAdjustPrice + ", triggerPrice = " + triggerPrice1
                + ", triggerPrice2 = " + triggerPrice2 + ", triggerPrice3 = " + triggerPrice3
                + ", \n   maxPrice = " + maxPrice + ", minPrice = " + minPrice
                + ", isBuy = " + isBuy + ", isSell = " + isSell
                + " >> " + (shouldTrigger?"true":"false"));
        return shouldTrigger;
    }

    public void triggerPendingOrder(StockOrder stockOrder) throws InsufficientCashException, InvalidOrderTypeException,
            RunnableException, OrderIdException, UnsupportedOrderActionException, CannotCreateStockInfo {
        Order order = stockOrder.order;
        if (order.orderType().equals(OrderType.TRAIL)) {
            triggerTrailOrder(stockOrder);
        } else {
            throw new InvalidOrderTypeException(order);
        }
    }
}