package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Decimal;
import com.ib.client.Order;
import com.ib.client.Types;
import org.jetbrains.annotations.NotNull;

public class SimpleRebalancingStock {
    public static Order rebalance(StockInfo stockInfo, double totalMarketValue) {
        double targetValue = stockInfo.getTargetShare() * totalMarketValue;
        double change = targetValue - stockInfo.getMarketValue();
        double quantity = 0;
        int qty = 1;

        Types.SecType type = stockInfo.getType();
        if (type == Types.SecType.CRYPTO || type == Types.SecType.FUND) {
            quantity = change / stockInfo.getPrice();
        } else {
            quantity = qty = (int) (change > 0 ?
                    Math.floor(change / stockInfo.getPrice()) :
                    Math.round(change / stockInfo.getPrice()));
        }

        SimpleRebalanceStrategy.log.debug("rebalance" +
                " symbol=" + stockInfo.getSymbol() +
                " mktVal=" + stockInfo.getMarketValue() +
                " tgtVal=" + targetValue +
                " change=" + change +
                " price=" + stockInfo.getPrice() +
                " multiplier=" + stockInfo.getMultiplier() +
                " qty=" + quantity);

        if (qty == 0 || ( stockInfo.getPortfolio() != null &&
                Math.abs(change) < stockInfo.getPortfolio().getMinimumOrder() ) ) {
            SimpleRebalanceStrategy.log.debug("no order for " + stockInfo.getSymbol());
            return null;
        }
        Order order = createRebalancingOrder(stockInfo.getType(), change, quantity);

        return order;
    }

    @NotNull
    public static Order createRebalancingOrder(Types.SecType type, double change, double quantity) {
        Order order = new Order();
        order.action(change > 0 ? Types.Action.BUY : Types.Action.SELL);
        order.orderType("MKT");

        // enforce orders execute while the information is fresh
        // NOTE: FUND must be type Market / tif Day
        // NOTE: CRYPTO must have IOC
        // code=10206 msg=Non-zero cash quantity cannot contain more than 2 decimal.
        change = Math.floor(Math.abs(change) * 100.0) / 100.0;
        // Non-zero total quantity cannot contain more than 8 decimal.
        Decimal qty = Decimal.get(Math.floor(Math.abs(quantity)*100000000.0)/100000000.0);
        if (type == Types.SecType.CRYPTO) {
            order.tif(Types.TimeInForce.IOC);
            if (order.action() == Types.Action.BUY) {
                order.cashQty(change);
            }
            order.totalQuantity(qty);
        } else if (type == Types.SecType.FUND) {
            if (order.action() == Types.Action.BUY) {
                order.cashQty(change);
            } else {
                // ERR-ID 2, 10207, For funds non-zero Order Size cannot contain more than 3 decimals.
                qty = Decimal.get(Math.floor(Math.abs(quantity)*1000.0)/1000.0);
                order.totalQuantity(qty);
            }
            order.tif(Types.TimeInForce.DAY);
        } else {
            order.totalQuantity(qty);
            order.tif(Types.TimeInForce.DAY);
        }
        // TODO: Set limits on order values?
        return order;
    }
}
