package com.dotstar.dstrader.paper;


import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.standalone.TestUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

@Test
public class TestOrders {
    @DataProvider(name="orderOne")
    public Object[][] dpOrderOne() {
        return new Object[][]{
//                {"SPXL",  "STK"},
//                {"SOXL",  "STK"},
//                {"TECL",  "STK"},
//                {"IAU",   "STK"},
                {"BTC", "CRYPTO"},
                {"BCH", "CRYPTO"},
                {"ETH", "CRYPTO"},
                {"LTC", "CRYPTO"},
        };
    }

    @Test(dataProvider = "orderOne")
    public void testRebalancingOrder(String symbol, String type)
            throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrderAuto(false, symbol, type, true, false);
    }

    @DataProvider(name="order1")
    public Object[][] dpOrder1() {
        return new Object[][]{
                {"LTC", "CRYPTO", 102.24579964169999, 1.5153401511783013},
        };
    }

    @Test(dataProvider = "order1")
    public void testRebalancingOrder1(String symbol, String type, double change, double qty)
            throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrder(false, symbol, type, true, false, change, qty);
    }

    @DataProvider(name="orderOneEOD")
    public Object[][] dpOrderOneEOD() {
        return new Object[][]{
                {"IUSB", "STK"},
                {"GTIP", "STK"},
//                {"FTBFX", "FUND"},// No trading permissions
//                {"FIPDX", "FUND"},// No trading permissions
//                {"VINIX", "FUND"},// No trading permissions
        };
    }

    @Test(dataProvider = "orderOneEOD")
    public void testRebalancingOrderEOD(String symbol, String type)
            throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrderAuto(false, symbol, type, false, false);
    }
}
