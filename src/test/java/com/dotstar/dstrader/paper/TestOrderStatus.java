package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.standalone.TestUtils;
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

//    @Test(expectedExceptions = SkipException.class)
    public void testOrderFilled() throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Is connected");

        ibWrapper.mainClient().reqGlobalCancel();
        IBOrderExecutor executor = new IBOrderExecutor(ibWrapper);
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.getPriceUpdateManager().updateMissingPrices();
        StockOrder stockOrder = TestUtils.createStockMarketOrder(portfolioManager, "SPXL", 2);
        portfolioManager.getPortfolio().setCashValue(1000000.0);
        executor.placeOrder(stockOrder, 1000000.0);
        OrderStatusController osc = ibWrapper.getOrderStatusController();
        osc.setOrderExecutionTimeout(3*1000);
        try {
            TradingHours.validateTradingHours(LocalDateTime.now());
            Assert.assertTrue(osc.waitForOrderStatus(stockOrder, OrderStatus.Filled));
        } catch (MarketIsClosedException e) {
            e.printStackTrace();
            ibWrapper.mainClient().reqGlobalCancel();
            ibWrapper.disconnect();
            throw new SkipException("CANNOT TEST ORDER OUT OF TRADING HOURS");
        }
        ibWrapper.disconnect();
    }

    public void testPlanFilled() throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Is connected");

        ibWrapper.mainClient().reqGlobalCancel();
        OrderStatusController osc = ibWrapper.getOrderStatusController();

        osc.updateOpenOrders();

        IBOrderExecutor executor = new IBOrderExecutor(ibWrapper);
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        StockOrder stockOrder = TestUtils.createStockMarketOrder(portfolioManager, "SPXL", 2);
        portfolioManager.getPortfolio().setCashValue(1000000.0);
        executor.placeOrder(stockOrder, 1000000.0);

        Plan plan = new Plan();
        plan.addOrder(stockOrder);

        osc.setOrderExecutionTimeout(3*1000);
        try {
            TradingHours.validateTradingHours(LocalDateTime.now());
            Assert.assertTrue(osc.waitForOrderStatus(stockOrder, OrderStatus.Filled),
                    "No filled orders returned for " + stockOrder.stockInfo.getSymbol());
        } catch (MarketIsClosedException e) {
            e.printStackTrace();
            ibWrapper.mainClient().reqGlobalCancel();
            ibWrapper.disconnect();
            throw new SkipException("CANNOT TEST ORDER OUT OF TRADING HOURS");
        }
        ibWrapper.mainClient().reqGlobalCancel();
        ibWrapper.disconnect();
    }

}
