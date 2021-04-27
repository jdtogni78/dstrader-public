package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.orders.IBOrderExecutor;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.Plan;
import com.dotstar.dstrader.portfolio.orders.StockOrder;
import org.testng.annotations.Test;

@Test
public class TestOrderStatus {
    @Test(expectedExceptions = Exception.class)
    public void testOrderPending() throws Exception {
        new PortfolioManager();
        SimpleWrapper.mainWrapper().connect();
        IBOrderExecutor executor = new IBOrderExecutor();
        StockOrder stockOrder = TestUtils.createStockOrder("SPY", 1);
        executor.placeOrder(stockOrder);
        OrderStatusController osc = OrderStatusController.getMain();
        osc.setOrderExecutionTimeout(3*1000);
        osc.waitForOrderFullfillment(stockOrder);
    }

    @Test(expectedExceptions = Exception.class)
    public void testPlanPending() throws Exception {
        new PortfolioManager();
        SimpleWrapper.mainWrapper().connect();
        IBOrderExecutor executor = new IBOrderExecutor();
        StockOrder stockOrder = TestUtils.createStockOrder("SPY", 1);
        executor.placeOrder(stockOrder);

        Plan plan = new Plan();
        plan.add(stockOrder);

        OrderStatusController osc = OrderStatusController.getMain();
        osc.setOrderExecutionTimeout(3*1000);
        osc.waitForPlanFullfillment(plan);
    }
}
