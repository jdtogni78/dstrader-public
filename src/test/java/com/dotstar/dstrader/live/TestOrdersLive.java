package com.dotstar.dstrader.live;


import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.standalone.TestUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

@Test
public class TestOrdersLive {
    @DataProvider(name="orderOne")
    public Object[][] dpOrderOne() {
        return new Object[][]{
                {"SPXL",  "STK"},
                {"IAU",   "STK"},
//                {"BTC", "CRYPTO"},
                {"LTC", "CRYPTO"},
        };
    }

    @Test(dataProvider = "orderOne")
    public void testRebalancingOrder(String symbol, String type) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrder(true, symbol, type, true, false);
    }

    @DataProvider(name="orderOneEOD")
    public Object[][] dpOrderOneEOD() {
        return new Object[][]{
                {"FTBFX", "FUND"},
                {"FIPDX", "FUND"},
        };
    }

    //FTBFX SELL MKT 278.471 est price: $11.05 est total: $3,077.11
    //FIPDX SELL MKT 14.636 est price: $11.62 est total: $170.07
    //ERR-ID 43, 10244, Cash Quantity cannot be used for this order
    //ERR-ID 44, 10244, Cash Quantity cannot be used for this order
    @Test(dataProvider = "orderOneEOD")
    public void testRebalancingOrderEOD(String symbol, String type) throws RunnableException, CannotCreateStockInfo,
            InvalidOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrder(true, symbol, type, false, false);
    }

}
