package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.orders.*;
import com.ib.client.OrderStatus;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test
public class TestOrderStatus {
    @Test(expectedExceptions = Exception.class)
    public void testOrderPending() throws Exception {
        new PortfolioManager();
        SimpleWrapper.port = 7497;
        SimpleWrapper.mainWrapper().connect();
        IBOrderExecutor executor = new IBOrderExecutor();
        StockOrder stockOrder = TestUtils.createStockOrder("SPXL", 1);
        executor.placeOrder(stockOrder);
        OrderStatusController osc = OrderStatusController.getMain();
        osc.setOrderExecutionTimeout(3*1000);
        Assert.assertTrue(osc.waitForOrderFill(stockOrder));
    }

    public void testPlanFilled() throws Exception {
        new PortfolioManager();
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
    }
}
