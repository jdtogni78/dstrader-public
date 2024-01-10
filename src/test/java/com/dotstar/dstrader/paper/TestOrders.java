package com.dotstar.dstrader.paper;


import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.standalone.TestUtils;
import com.ib.client.OrderStatus;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.function.Consumer;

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
        TestUtils.rebalancingOrderAuto(false, TestUtils.accountNamePaper, symbol, type, true, false, null, OrderStatus.Filled);
    }

    // This test only works in live mode
//    public void testRebalancingOrderBadAccount()
//            throws RunnableException, CannotCreateStockInfo,
//            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
//            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
//            InvalidOrderTypeException {
//        String symbol = "SPXL";
//        String type = "STK";
//
//        PortfolioUtils.setTimeout(2*1000);
//        Configurator.setRootLevel(Level.DEBUG);
//        Consumer<PortfolioManager> adjuster = (PortfolioManager pm) -> {
//            pm.getPortfolio().setAccountName("BADACCOUNT");
//        };
//        TestUtils.rebalancingOrderAuto(false, TestUtils.accountNamePaper, symbol, type, true, false,
//                adjuster, OrderStatus.Cancelled);
//    }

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
        TestUtils.rebalancingOrder(false, TestUtils.accountNamePaper, symbol, type, true, false,
                change, qty, null, OrderStatus.Filled);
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
        TestUtils.rebalancingOrderAuto(false, TestUtils.accountNamePaper, symbol, type, false, false, null, OrderStatus.Filled);
    }
}
