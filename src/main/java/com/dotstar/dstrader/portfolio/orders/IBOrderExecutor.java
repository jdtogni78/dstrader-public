package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.exceptions.InsufficientCashException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderActionException;
import com.dotstar.dstrader.portfolio.exceptions.OrderIdException;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.function.BooleanSupplier;

public class IBOrderExecutor extends OrderExecutor {
    static Logger log = LogManager.getLogger("OrderExecutor");
    private IBWrapper ibWrapper;

    public IBOrderExecutor(IBWrapper ibWrapper) {
        this.ibWrapper = ibWrapper;
        this.orderStatusController = ibWrapper.getOrderStatusController();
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

    public void placeOrder(StockOrder so) throws RunnableException, OrderIdException, InsufficientCashException, InvalidOrderActionException {
        super.placeOrder(so);

        int orderId = getNextOrderId();
        so.order.orderId(orderId);
        RunReport.log.info("Placing IB order " + orderId + " for " + so.stockInfo.getSymbol());
        ibWrapper.mainClient().placeOrder(orderId, so.stockInfo.getContract(), so.order);
    }

    @Override
    public void cancelOrder(StockOrder stockOrder) {
        ibWrapper.mainClient().cancelOrder(stockOrder.order.orderId());
    }
}
