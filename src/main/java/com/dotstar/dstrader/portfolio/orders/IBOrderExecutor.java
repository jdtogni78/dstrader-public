package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import com.ib.client.Contract;
import com.ib.client.Order;
import com.ib.client.OrderType;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.function.BooleanSupplier;

public class IBOrderExecutor extends OrderExecutor {
    static Logger log = LogManager.getLogger("IBOrderExecutor");
    private IBWrapper ibWrapper;

    public IBOrderExecutor(IBWrapper ibWrapper) {
        this.ibWrapper = ibWrapper;
    }

    private static int nextOrderId;

    public static void nextValidId(int orderId) {
        log.debug("nextValidId orderId = " + orderId);
        nextOrderId = orderId;
    }

    public int getNextOrderId() throws RunnableException, OrderIdException {
        if (nextOrderId == 0) {
            BooleanSupplier cond = () -> (nextOrderId != 0);
            RunnableWithException start = () -> {
                ibWrapper.validateConnection();
                ibWrapper.mainClient().reqIds(-1);
            };
            PortfolioUtils.waitAndRetry(ibWrapper, cond, start);

            if (!cond.getAsBoolean()) {
                throw new OrderIdException("getNextOrderId wasnt updated");
            }
        } else {
            nextOrderId++;
        }
        return nextOrderId;
    }

    /**
     * Validate crypto order configuration before placement.
     * This catches misconfigured contracts that TWS might accept but will fail silently.
     *
     * @param so Stock order to validate
     * @throws InvalidOrderTypeException if crypto order is misconfigured
     */
    private void validateCryptoOrder(StockOrder so) throws InvalidOrderTypeException, CannotCreateStockInfo {
        if (so.stockInfo.getType() != Types.SecType.CRYPTO) {
            return; // Not crypto, skip validation
        }

        Contract contract = so.stockInfo.getContract();
        String exchange = contract.exchange();
        String symbol = so.stockInfo.getSymbol();

        // CRITICAL: Crypto must use PAXOS or ZEROHASH, never SMART
        if ("SMART".equals(exchange)) {
            String error = String.format(
                "❌ INVALID CRYPTO CONTRACT: %s uses exchange='SMART'. " +
                "Crypto orders MUST use 'PAXOS' or 'ZEROHASH' (not SMART routing). " +
                "This configuration causes silent order rejections! " +
                "Fix: Change StockInfo.CryptoContract() to use exchange='PAXOS'",
                symbol
            );
            RunReport.loggedError(error);
            throw new InvalidOrderTypeException(error);
        }

        // Validate cashQty for BUY orders
        Order order = so.order;
        if (order.action() == Types.Action.BUY) {
            if (OrderUtils.isUndef(order.cashQty())) {
                throw new InvalidOrderTypeException(
                    "Crypto BUY order missing cashQty parameter: " + symbol
                );
            }
        }

        // Validate TIF for MKT orders
        if (order.orderType() == OrderType.MKT) {
            if (!Types.TimeInForce.IOC.equals(order.tif())) {
                throw new InvalidOrderTypeException(
                    String.format("Crypto MKT order must use TIF=IOC: %s (got %s)",
                        symbol, order.tif())
                );
            }
        }

        log.info("✓ Crypto order validated: " + symbol + " on " + exchange);
    }

    public void placeOrder(StockOrder so, double cashAvailable) throws RunnableException, OrderIdException, InsufficientCashException, UnsupportedOrderActionException, InvalidOrderTypeException, CannotCreateStockInfo {
        super.placeOrder(so, cashAvailable);

        // Validate crypto orders before placement (prevent silent rejections)
        validateCryptoOrder(so);

        int orderId = getNextOrderId();
        so.order.orderId(orderId);
        if (getDryRun()) {
            RunReport.info("DRY RUN - Skip order " + orderId + " for " + so.stockInfo.getSymbol());
            return;
        } else {
            RunReport.info("Placing IB order " + orderId + " for " + so.stockInfo.getSymbol());
            ibWrapper.mainClient().placeOrder(orderId, so.stockInfo.getContract(), so.order);

            // Register placed order for tracking (detect silent rejections)
            ibWrapper.getOrderStatusController().registerPlacedOrder(
                orderId,
                so.stockInfo.getSymbol(),
                so.stockInfo.getType(),
                so.stockInfo.getContract().exchange()
            );
        }
    }

    @Override
    public void cancelOrder(Order order) {
        // dont cancel if dry run is on
        if (getDryRun()) {
            RunReport.info("DRY RUN - Skip cancel order " + order.orderId());
            return;
        }
        ibWrapper.mainClient().cancelOrder(order.orderId(), null);
    }

    @Override
    public void resetOrderStatus() {
        ibWrapper.getOrderStatusController().reset();
    }
}
