package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Decimal;
import com.ib.client.Order;
import com.ib.client.OrderType;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;

import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.currencyFormat;
import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.numberFormat;

public class OrderUtils {
    static Logger log = LogManager.getLogger("OrderUtils");

//[Thread-3] 2022-04-14 11:52:54,289 ERROR IBWrapper            - ERR-ID 5, 10207, For funds non-zero Order Size cannot contain more than 3 decimals.
//[Thread-3] 2022-04-14 11:52:54,290 ERROR RunReport            - Error id=5 code=10207 msg=For funds non-zero Order Size cannot contain more than 3 decimals.

    protected static boolean shouldOrder(StockInfo stockInfo, double targetValue, double dollarAmount) {
        double quantity = getQuantityFromDollarAmount(stockInfo, dollarAmount);
        log.info("rebalance" +
                " symbol=" + stockInfo.getSymbol() +
                " mktVal=" + stockInfo.getMarketValue() +
                " tgtVal=" + targetValue +
                " change=" + dollarAmount +
                " price=" + stockInfo.getPrice() +
                " multiplier=" + stockInfo.getMultiplier() +
                " qty=" + quantity);

        Types.SecType type = stockInfo.getType();
        boolean isFundOrCrypto = type == Types.SecType.CRYPTO || type == Types.SecType.FUND;
        boolean isZeroQTYNonFC = !isFundOrCrypto && (int) quantity == 0; // TODO: ignore non fund or crypto!?
        boolean lessThanMinimumOrder = stockInfo.getPortfolio() != null &&
                Math.abs(dollarAmount) < stockInfo.getPortfolio().getMinimumOrder();
        boolean shouldOrder = true;
        if (isZeroQTYNonFC || lessThanMinimumOrder) {
            SimpleRebalanceStrategy.log.debug("no order for " + stockInfo.getSymbol());
            shouldOrder = false;
        }
        return shouldOrder;
    }

    private static double getQuantityFromDollarAmount(StockInfo stockInfo, double dollarAmount) {
        double quantity;
        Types.SecType type = stockInfo.getType();
        boolean isFundOrCrypto1 = type == Types.SecType.CRYPTO || type == Types.SecType.FUND;
        if (isFundOrCrypto1) {
            quantity = dollarAmount / stockInfo.getPrice();
        } else {
            assert stockInfo.getPrice() > 0;
            quantity = (int) (dollarAmount > 0 ?
                    Math.floor(dollarAmount / stockInfo.getPrice()) :
                    Math.round(dollarAmount / stockInfo.getPrice()));
        }
        return quantity;
    }

    // For example, if the last traded price is $15,
    // you set the trail to $1 and the STP to $13 and the limit to $12.50, 50 cents below the stop price,
    // the stock then rises to $17 your new STP price will be $16,
    // and the order will be triggered if the stock price falls to $16 with a limit price of $15.50.
    // If, however, the stock price doesn’t improve from $15 and starts to fall,
    // a stop will be reached at $13 and the market order of $12.50 will be activated.
    public static Order createTrailingStopOrder(StockInfo stockInfo, double dollarAmount) {
        Order order = new Order();
        order.action(dollarAmount > 0 ? Types.Action.BUY : Types.Action.SELL);
        order.orderType(OrderType.TRAIL);
        order.account(stockInfo.getPortfolio().getAccountName()); // prevent orders from being mixed up
        setQuantityFromDollarAmount(order, stockInfo, dollarAmount);
        setTimeInForce(order, stockInfo.getType());

        double trailBy = stockInfo.getDeviationTrigger();
        order.trailingPercent(trailBy);
        double price = stockInfo.getPrice();
        double factor = isBuy(order) ? 1 + trailBy : 1 - trailBy;
        double stopPrice = getStopPrice(order, price * factor, price, factor);
        order.trailStopPrice(stopPrice);

        return order;
    }

    public static void printOrder(Order order) {
        log.info(" ORDER " + (order.orderId()==0?"":order.orderId() + ": ") +
                order.action() + " " +
                order.orderType() + " " +
                order.tif() +
                (isUndef(order.totalQuantity().longValue())? "": " tQty=" + order.totalQuantity()) +
                (isUndef(order.cashQty())? "": " cQty=" + order.cashQty()) +
                (isUndef(order.trailStopPrice())? "": " tStop=" + currencyFormat.format(order.trailStopPrice())) +
                " "
        );
    }

    @NotNull
    public static Order createMarketOrder(StockInfo stockInfo, double dollarAmount) {
        Order order = new Order();
        order.action(dollarAmount > 0 ? Types.Action.BUY : Types.Action.SELL);
        order.orderType(OrderType.MKT);
        order.account(stockInfo.getPortfolio().getAccountName()); // prevent orders from being mixed up
        log.debug("[set order] " + stockInfo.getSymbol()
                + " action=" + order.action()
                + " type=" + order.orderType()
                + " account=" + order.account());

        setQuantityFromDollarAmount(order, stockInfo, dollarAmount);
        setTimeInForce(order, stockInfo.getType());
        // TODO: Set limits on order values?
        return order;
    }

    public static void setQuantityFromDollarAmount(Order order, StockInfo stockInfo, double dollarAmount) {
        Types.SecType type = stockInfo.getType();
        double quantity = getQuantityFromDollarAmount(stockInfo, dollarAmount);
        // enforce orders execute while the information is fresh
        // NOTE: FUND must be type Market / tif Day
        // NOTE: CRYPTO must have IOC
        // code=10206 msg=Non-zero cash quantity cannot contain more than 2 decimal.
        dollarAmount = Math.floor(Math.abs(dollarAmount) * 100.0) / 100.0;
        // Non-zero total quantity cannot contain more than 8 decimal.
        Decimal qty = Decimal.get(Math.floor(Math.abs(quantity)*100000000.0)/100000000.0);
        if (type == Types.SecType.CRYPTO) {
            if (order.action() == Types.Action.BUY) {
                log.debug("[set order] crypto buy set cashQty=" + dollarAmount);
                order.cashQty(dollarAmount);
            } else {
                log.debug("[set order] crypto sell set totalQty=" + qty);
                order.totalQuantity(qty);
            }
        } else if (type == Types.SecType.FUND) {
            if (order.action() == Types.Action.BUY) {
                log.debug("[set order] fund buy set cashQty=" + dollarAmount);
                order.cashQty(dollarAmount);
            } else {
                // ERR-ID 2, 10207, For funds non-zero Order Size cannot contain more than 3 decimals.
                qty = Decimal.get(Math.floor(Math.abs(quantity)*1000.0)/1000.0);
                log.debug("[set order] fund sell set totalQty=" + qty);
                order.totalQuantity(qty);
            }
        } else {
            log.debug("[set order] stock set totalQty=" + qty);
            order.totalQuantity(qty);
        }
    }

    private static void setTimeInForce(Order order, Types.SecType type) {
        if (type == Types.SecType.CRYPTO) {
            log.debug("[set order] crypto set tif=IOC");
            order.tif(Types.TimeInForce.IOC);
//        } else if (type == Types.SecType.FUND) {
//            order.tif(Types.TimeInForce.DAY);
        } else {
            log.debug("[set order] stock set tif=DAY");
            order.tif(Types.TimeInForce.DAY);
        }
    }

    public static double getStopPrice(Order order, double prevStopPrice, double stopAdjustPrice, double factor) {
        boolean isBuy = isBuy(order);
        double newStopPrice = stopAdjustPrice * factor; // could be ydayClosePrice
        double stopPrice = prevStopPrice;
        if (isUndef(prevStopPrice)) {
            stopPrice = newStopPrice;
        } else if (isBuy && newStopPrice < prevStopPrice) {
            stopPrice = newStopPrice;
        } else if (!isBuy && newStopPrice > prevStopPrice) {
            stopPrice = newStopPrice;
        }
        return stopPrice;
    }

    public static boolean isUndef(double value) {
        return value == IBWrapper.UNDEF_DOUBLE;
    }

    public static boolean isBuy(Order order) {
        return order.action() == Types.Action.BUY;
    }

}
