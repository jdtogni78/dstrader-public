package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderActionException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderSizeException;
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
                    numberFormat.format(so.getQuantity()) + " " +
                    "est price: " + currencyFormat.format(so.stockInfo.getPrice()) + " " +
                    (so.stockInfo.getMultiplier()!=1? "mult:" + so.stockInfo.getMultiplier() + "x ":"") +
                    "est total: " + currencyFormat.format(so.getCost())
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

    public void validateOrder() throws InvalidOrderSizeException, InvalidOrderActionException {
        if (order.action() == null) {
            throw new InvalidOrderActionException("Invalid action on order " + order.orderId());
        }

        double maxSingleOrder = stockInfo.getPortfolio().getMaxSingleOrder();
        double cost = getCost();
        double percent = cost/stockInfo.getPortfolio().updateTotalMarketValue();
        double err = 0.001;

        // absolute value, so sales also apply
        if (maxSingleOrder < percent - err) {
            String msg = "Order violates max single order (" + PortfolioUtils.percentFormat.format(maxSingleOrder) + "): "
                    + PortfolioUtils.percentFormat.format(percent);
            RunReport.runError(msg);
            throw new InvalidOrderSizeException(msg);
        }
    }

    public double getCost() {
        if (stockInfo.getType() == Types.SecType.FUND) {
            return order.cashQty();
        } else {
            return stockInfo.getPriceOf(order.totalQuantity().value().doubleValue());
        }
    }

    public double getQuantity() {
        if (stockInfo.getType() == Types.SecType.FUND) {
            return stockInfo.getQuantityFor(order.cashQty());
        } else {
            return order.totalQuantity().value().doubleValue();
        }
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
