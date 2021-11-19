package com.dotstar.dstrader.live;


import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.standalone.TestUtils;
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
import com.ib.client.OrderStatus;
import com.ib.client.Types;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

@Test
public class TestOrdersLive {
    @DataProvider(name="orderOne")
    public Object[][] dpOrderOne() {
        return new Object[][]{
//                {"SPXL",  "STK"},
//                {"SOXL",  "STK"},
//                {"TECL",  "STK"},
//                {"IAU",   "STK"},
                {"BTC", "CRYPTO"}, //API does not support trading in fractions for CashQty orders.
                // Projected Size multiplied by Cash Quantity Estimate Factor will be rounded up to whole shares/contracts.
                // Restriction is specified in Precautionary Settings of Global Configuration/Presets.
//                {"BCH", "CRYPTO"},
//                {"ETH", "CRYPTO"},
//                {"LTC", "CRYPTO"},
        };
    }

    @Test(dataProvider = "orderOne")
    public void testRebalancingOrder(String symbol, String type) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        Configurator.setRootLevel(Level.DEBUG);
        rebalancingOrder(symbol, type, true);
    }

    @DataProvider(name="orderOneEOD")
    public Object[][] dpOrderOneEOD() {
        return new Object[][]{
                {"FTBFX", "FUND"},// wont complete...
                {"FIPDX", "FUND"},
        };
    }

    @Test(dataProvider = "orderOneEOD")
    public void testRebalancingOrderEOD(String symbol, String type) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        Configurator.setRootLevel(Level.DEBUG);
        rebalancingOrder(symbol, type, false);
    }

    public void rebalancingOrder(String symbol, String type, boolean fill) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        Configurator.setRootLevel(Level.DEBUG);
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager pm = ibWrapper.getPortfolioManager();
        Portfolio p = pm.getPortfolio();

        p.deleteAllStocks();

        StockInfo stockInfo = TestUtils.createStockInfo(pm, symbol, type);
        p.add(stockInfo);

        ibWrapper.port = ibWrapper.tws_live_port;
        p.setAccountName("U0000005");
//        ibWrapper.port = IBWrapper.ib_paper_port;
//        p.setAccountName("DU0000001");

        ibWrapper.connect();
        // remove left overs
        ibWrapper.mainClient().reqGlobalCancel();

        pm.accountManager().updateAccountList();
        pm.accountManager().updateCurrentAccount();
        pm.priceUpdateManager().updateMissingPrices();

        p.deleteAllStocks();

        IBOrderExecutor executor = new IBOrderExecutor(ibWrapper);
        p.add(stockInfo);

        Plan plan = new Plan();
        Order order;
        double change;
        double qty;
        if (stockInfo.getType() == Types.SecType.FUND || stockInfo.getType() == Types.SecType.CRYPTO) {
            change = 10.0;
            qty = change / stockInfo.getPrice();
        } else {
            change = stockInfo.getPrice();
            qty = 1;
        }
        order = SimpleRebalancingStock.createRebalancingOrder(
                stockInfo.getType(), change, qty);
        StockOrder stockOrder = new StockOrder(stockInfo, order);
        plan.add(stockOrder);

        OrderStatusController osc = ibWrapper.getOrderStatusController();
        osc.setOrderExecutionTimeout(10*1000);

        // Order one
        executor.placeOrder(stockOrder);
        if (fill) {
            Assert.assertTrue(osc.waitForPlanOrderStatus(plan, OrderStatus.Filled));
        } else {
            Assert.assertTrue(osc.waitForPlanOrderStatus(plan, OrderStatus.PreSubmitted));
            IBOrderExecutor exec = new IBOrderExecutor(ibWrapper);
            for (StockOrder so: plan.getOrders()) {
                exec.cancelOrder(so);
            }
        }

        // Now revert
        order = SimpleRebalancingStock.createRebalancingOrder(
                stockInfo.getType(), - change, qty);
        stockOrder = new StockOrder(stockInfo, order);
        executor.placeOrder(stockOrder);

        if (fill) {
            Assert.assertTrue(osc.waitForPlanOrderStatus(plan, OrderStatus.Filled));
        } else {
            Assert.assertTrue(osc.waitForPlanOrderStatus(plan, OrderStatus.PreSubmitted));
            IBOrderExecutor exec = new IBOrderExecutor(ibWrapper);
            for (StockOrder so: plan.getOrders()) {
                exec.cancelOrder(so);
            }
        }

        ibWrapper.disconnect();
        Thread.sleep(300);
    }
}
