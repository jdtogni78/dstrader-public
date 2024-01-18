package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.UnsupportedOrderActionException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderSizeException;
import com.dotstar.dstrader.portfolio.orders.OrderUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Order;
import com.ib.client.OrderStatus;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.currencyFormat;
import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.numberFormat;

public class StockOrder {
    static final Logger log = LogManager.getLogger("StockOrder");

    public StockInfo stockInfo;
    public Order order;
    public boolean started;
    public long orderPlacedTimestamp;
    private final List<OrderUpdate> statuses = new ArrayList<>();
    private transient final long stockFillTimeout = 4*60*1000;
    private transient final long mutualFundFillTimeout = 3*24*60*60*1000;

    public StockOrder(StockInfo stockInfo, Order order) {
        this.stockInfo = stockInfo;
        this.order = order;
    }

    public void report() {
        StockOrder so = this;
        RunReport.log.info(" " + (so.order.orderId()==0?"":so.order.orderId() + " ") +
                so.stockInfo.getSymbol() + " " +
                so.order.action() + " " +
                so.order.orderType() + " " +
                stockInfo.portfolio.runState.getProcessingDateTimeString() + " " +
                so.order.tif() +
                " qty=" + numberFormat.format(so.getQuantity()) +
                (OrderUtils.isUndef(so.order.totalQuantity().longValue())? "": " tQty=" + so.order.totalQuantity() + " ") +
                (OrderUtils.isUndef(so.order.cashQty())? "": " cQty=" + so.order.cashQty() + " ") +
                (OrderUtils.isUndef(so.order.trailStopPrice())? "": " tStop=" + currencyFormat.format(so.order.trailStopPrice()) + " ") +
                "estPrice=" + currencyFormat.format(so.stockInfo.getPrice()) + " " +
                (so.stockInfo.getMultiplier()!=1? "mult:" + so.stockInfo.getMultiplier() + "x ":"") +
                "estTotal=" + currencyFormat.format(so.getCost())
        );
    }

    public void addUpdate(OrderUpdate update) {
        statuses.add(update);
    }

    public List<OrderUpdate> getStatuses() {
        return statuses;
    }

    public boolean shouldCancel() {
        boolean isNotFilled = countStatus(OrderStatus.Filled)==0;
        return isNotFilled && isFillingDue();
    }

    private long countStatus(OrderStatus status) {
        long count = getStatuses().stream().map(update -> update.getStatus() == status).count();
        log.debug("Order " + order.orderId() + " for " + stockInfo.getSymbol() + "count " + status + " " + count);
        return count;
    }

    private boolean isFillingDue() {
        long wait = stockFillTimeout;
        if (stockInfo.getType() == Types.SecType.FUND) {
            // funds take a day to fill
            wait = mutualFundFillTimeout;
        }
        boolean isDue = orderPlacedTimestamp + wait > System.currentTimeMillis();
        log.debug("Order " + order.orderId() + " for " + stockInfo.getSymbol() + " started by " + (orderPlacedTimestamp /60000)
                + " is due (" + (System.currentTimeMillis()/60000) + ")? " + isDue);
        return isDue;
    }

    public void validateOrder() throws InvalidOrderSizeException, UnsupportedOrderActionException {
        validateOrder(this);
    }

    public static void validateOrder(StockOrder so) throws InvalidOrderSizeException, UnsupportedOrderActionException {
        Order order = so.order;
        StockInfo stockInfo = so.stockInfo;
        if (order.action() == null) {
            throw new UnsupportedOrderActionException(order);
        }

        double maxSingleOrder = stockInfo.getPortfolio().getMaxSingleOrder();
        double cost = getAbsCost(so);
        double percent = cost/stockInfo.getPortfolio().updateTotalMarketValue();
        double err = 0.006;

        // absolute value, so sales also apply
        if (maxSingleOrder < percent - err) {
            String msg = "Order violates max single order (" + PortfolioUtils.percentFormat.format(maxSingleOrder) + "): "
                    + PortfolioUtils.percentFormat.format(percent);
            RunReport.runError(msg);
            throw new InvalidOrderSizeException(msg);
        }
    }

    public double getAbsCost() {
        return getAbsCost(this);
    }

    public static double getAbsCost(StockOrder so) {
        Order order = so.order;
        StockInfo stockInfo = so.stockInfo;
        if (stockInfo.getType() == Types.SecType.FUND || stockInfo.getType() == Types.SecType.CRYPTO) {
            if (order.action() == Types.Action.BUY) {
                return order.cashQty();
            }
        }
        return stockInfo.getPriceOf(order.totalQuantity().value().doubleValue());
    }

    public double getQuantity() {
        Types.SecType type = stockInfo.getType();
        if (type == Types.SecType.FUND || type == Types.SecType.CRYPTO) {
            if (order.action() == Types.Action.BUY) {
                return stockInfo.getQuantityFor(order.cashQty());
            }
        }
        return order.totalQuantity().value().doubleValue();
    }

    public double getCost() {
        if (order == null) return 0.0;
        Types.Action action = order.action();
        if (action == null) return 0.0;
        return (action.equals(Types.Action.SELL) ? -1 : 1) * getAbsCost();
    }

    // This makes more sense over all orders
//    private void validateCashReserve(double cost, double err) throws InsufficientCashException {
//        if (order.action() == Types.Action.BUY &&
//                cost > stockInfo.getPortfolio().getAvailableCash() - err) {
//            String message = "Cash required " + currencyFormat.format(cost) +
//                    " is more than available " + currencyFormat.format(stockInfo.getPortfolio().getAvailableCash());
//            RunReport.runError(message);
//            throw new InsufficientCashException(message);
//        }
//    }
}
