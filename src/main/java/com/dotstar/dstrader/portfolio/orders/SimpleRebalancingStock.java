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

        int quantity = (int) (change > 0 ?
                Math.floor(change/stockInfo.getPrice()) :
                Math.round(change/stockInfo.getPrice()));
        SimpleRebalanceStrategy.log.debug("rebalance mktVal="+stockInfo.getMarketValue()+" tgtVal="+targetValue+" change="+change+" price="+stockInfo.getPrice()+
                " multiplier="+stockInfo.getMultiplier()+" qty="+quantity);

        if (quantity == 0) { return null; }

        Order order = createRebalancingOrder(stockInfo.getType(), change, quantity);

        return order;
    }

    @NotNull
    public static Order createRebalancingOrder(Types.SecType type, double change, int quantity) {
        Order order = new Order();
        order.action(change > 0 ? Types.Action.BUY : Types.Action.SELL);
        order.orderType("MKT");

        // enforce orders execute while the information is fresh
        // NOTE: FUND must be type Market / tif Day
        order.tif(Types.TimeInForce.DAY);
        if (type == Types.SecType.FUND) {
            // code=10206 msg=Non-zero cash quantity cannot contain more than 2 decimal.
            order.cashQty(Math.floor(Math.abs(change)*100.0)/100.0);
        } else {
            order.totalQuantity(Decimal.get(Math.abs(quantity)));
        }
        // TODO: Set limits on order values?
        return order;
    }
}
