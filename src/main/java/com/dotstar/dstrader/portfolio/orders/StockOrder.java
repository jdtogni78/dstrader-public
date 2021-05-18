package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Order;
import com.ib.client.OrderStatus;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.currencyFormat;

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
                    currencyFormat.format(so.order.totalQuantity()) + " " +
                    "est price: " + currencyFormat.format(so.stockInfo.getPrice()) + " " +
                    (so.stockInfo.getMultiplier()!=1? "mult:" + so.stockInfo.getMultiplier() + "x ":"") +
                    "est total: " + currencyFormat.format(so.stockInfo.getPriceOf(so.order.totalQuantity()))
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
}
