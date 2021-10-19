package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.orders.*;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.ib.client.OrderStatus;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.Test;

import java.time.LocalDateTime;

@Test
public class TestOrderStatus {
    @Test(expectedExceptions = Exception.class)
    public void testOrderPending() throws Exception {
        PortfolioManager pm = new PortfolioManager();
        IBWrapper.port = 4002;
        IBWrapper.mainWrapper().connect();
        IBWrapper.mainClient().reqGlobalCancel();
        IBOrderExecutor executor = new IBOrderExecutor();
        StockOrder stockOrder = TestUtils.createStockOrder("SPXL", 1);
        executor.placeOrder(stockOrder);
        OrderStatusController osc = OrderStatusController.getMain();
        osc.setOrderExecutionTimeout(3*1000);
        try {
            TradingHours.validateTradingHours(LocalDateTime.now());
            Assert.assertTrue(osc.waitForOrderFill(stockOrder));
        } catch (MarketIsClosedException e) {
            e.printStackTrace();
            IBWrapper.mainClient().reqGlobalCancel();
            throw new SkipException("CANNOT TEST ORDER OUT OF TRADING HOURS");
        }
    }

    public void testPlanFilled() throws Exception {
        new PortfolioManager();
        IBWrapper.mainWrapper().reconnect();
        IBWrapper.mainClient().reqGlobalCancel();
        OrderStatusController osc = OrderStatusController.getMain();

        osc.updateOpenOrders();

        IBOrderExecutor executor = new IBOrderExecutor();
        StockOrder stockOrder = TestUtils.createStockOrder("SPY", 1);
        executor.placeOrder(stockOrder);

        Plan plan = new Plan();
        plan.add(stockOrder);

        osc.setOrderExecutionTimeout(3*1000);
        osc.orderStatus(stockOrder.order.orderId(), OrderStatus.Filled.toString(),
                1, 1, 1, 1, 1,1,1,null,1);
        osc.waitForPlanToFillOrders(plan);
        IBWrapper.mainClient().reqGlobalCancel();
    }

    // no exception
    public void testOrderReportNullPlan() {
        OrderStatusController.getMain().report(null);
    }
}
