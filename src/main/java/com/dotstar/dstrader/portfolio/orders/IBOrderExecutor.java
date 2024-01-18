package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import com.ib.client.Order;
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

    public void placeOrder(StockOrder so, double cashAvailable) throws RunnableException, OrderIdException, InsufficientCashException, UnsupportedOrderActionException, InvalidOrderTypeException, CannotCreateStockInfo {
        super.placeOrder(so, cashAvailable);

        int orderId = getNextOrderId();
        so.order.orderId(orderId);
        if (getDryRun()) {
            RunReport.log.info("DRY RUN - Skip order " + orderId + " for " + so.stockInfo.getSymbol());
            return;
        } else {
            RunReport.log.info("Placing IB order " + orderId + " for " + so.stockInfo.getSymbol());
            ibWrapper.mainClient().placeOrder(orderId, so.stockInfo.getContract(), so.order);
        }
    }

    @Override
    public void cancelOrder(Order order) {
        // dont cancel if dry run is on
        if (getDryRun()) {
            RunReport.log.info("DRY RUN - Skip cancel order " + order.orderId());
            return;
        }
        ibWrapper.mainClient().cancelOrder(order.orderId());
    }

    @Override
    public void resetOrderStatus() {
        ibWrapper.getOrderStatusController().reset();
    }
}
