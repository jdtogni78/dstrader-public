package com.dotstar.dstrader;


import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.orders.IBOrderExecutor;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalancingStock;
import com.ib.client.Order;
import com.ib.client.Types;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Random;

@Test
public class TestOrders {
    @DataProvider(name="orderOne")
    public Object[][] dpOrderOne() {
        return new Object[][]{
//                {"SPXL",  "STK"},
//                {"SOXL",  "STK"},
//                {"TECL",  "STK"},
                {"IAU",   "STK"},
                {"FTBFX", "FUND"},
                {"FIPDX", "FUND"},
//                {"BTC", "CRYPTO"},
        };
    }

    @Test(dataProvider = "orderOne")
    public void testRebalancingOrder(String symbol, String type) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        Configurator.setRootLevel(Level.DEBUG);

        PortfolioManager pm = new PortfolioManager();
        Portfolio p = PortfolioManager.mainPortfolioManager().getPortfolio();
        p.setAccountName("U0000005");

        p.deleteAllStocks();

        StockInfo stockInfo = TestUtils.createStockInfo(symbol, type);
        p.add(stockInfo);

        IBWrapper.port = IBWrapper.tws_live_port;
        IBWrapper.mainWrapper().connect(new Random().nextInt(1000));
        // remove left overs
        IBWrapper.mainClient().reqGlobalCancel();

        pm.accountManager().updateAccountList();
        pm.accountManager().updateCurrentAccount();
        pm.priceUpdateManager().updateMissingPrices();

        p.deleteAllStocks();

        IBOrderExecutor executor = new IBOrderExecutor();
        p.add(stockInfo);

        Plan plan = new Plan();

        Order order = SimpleRebalancingStock.createRebalancingOrder(
                stockInfo.getType(), stockInfo.getPrice(), 1);
        StockOrder stockOrder = new StockOrder(stockInfo, order);
        plan.add(stockOrder);

        // Order one
        executor.placeOrder(stockOrder);
        OrderStatusController osc = OrderStatusController.getMain();
        osc.setOrderExecutionTimeout(60*1000);
        Assert.assertTrue(osc.waitForPlanToFillOrders(plan));

        // Now revert
        stockOrder.order.action(Types.Action.SELL);
        executor.placeOrder(stockOrder);

        Assert.assertTrue(osc.waitForPlanToFillOrders(plan));

        IBWrapper.mainWrapper().disconnect();
        Thread.sleep(3000);
    }
}
