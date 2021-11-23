package com.dotstar.dstrader.live;


import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.orders.IBOrderExecutor;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalancingStock;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.dotstar.dstrader.standalone.TestUtils;
import com.ib.client.Order;
import com.ib.client.OrderStatus;
import com.ib.client.Types;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDateTime;

@Test
public class TestOrdersLive {
    @DataProvider(name="orderOne")
    public Object[][] dpOrderOne() {
        return new Object[][]{
                {"SPXL",  "STK"},
                {"IAU",   "STK"},
                {"BTC", "CRYPTO"},
        };
    }

    @Test(dataProvider = "orderOne")
    public void testRebalancingOrder(String symbol, String type) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrder(true, symbol, type, true);
    }

    @DataProvider(name="orderOneEOD")
    public Object[][] dpOrderOneEOD() {
        return new Object[][]{
                {"FTBFX", "FUND"},// No trading permissions
                {"FIPDX", "FUND"},// No trading permissions
        };
    }

    @Test(dataProvider = "orderOneEOD")
    public void testRebalancingOrderEOD(String symbol, String type) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrder(true, symbol, type, false);
    }

}
