package com.dotstar.dstrader.live;


import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.standalone.TestUtils;
import com.ib.client.OrderStatus;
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
    public void testRebalancingOrder(String symbol, String type)
            throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrderAuto(true, TestUtils.accountNameLive, symbol, type, true, false, null, OrderStatus.Filled);
    }

    public void testOtherAccount()
            throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        String symbol = "SPXL";
        String type = "STK";
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrderAuto(true, TestUtils.accountNameLive2, symbol, type, true, false, null, OrderStatus.Filled);
    }

    @DataProvider(name="orderOneEOD")
    public Object[][] dpOrderOneEOD() {
        return new Object[][]{
//                {"FTBFX", "FUND"},
                {"IUSB", "STK"},
//                {"FIPDX", "FUND"},
                {"GTIP", "STK"},
        };
    }

    //FTBFX SELL MKT 278.471 est price: $11.05 est total: $3,077.11
    //FIPDX SELL MKT 14.636 est price: $11.62 est total: $170.07
    //ERR-ID 43, 10244, Cash Quantity cannot be used for this order
    //ERR-ID 44, 10244, Cash Quantity cannot be used for this order
    @Test(dataProvider = "orderOneEOD")
    public void testRebalancingOrderEOD(String symbol, String type)
            throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        PortfolioUtils.setTimeout(2*1000);
        Configurator.setRootLevel(Level.DEBUG);
        TestUtils.rebalancingOrderAuto(true, TestUtils.accountNameLive, symbol, type, false, false, null, OrderStatus.Filled);
    }

    @DataProvider(name="order1")
    public Object[][] dpOrder1() {
        return new Object[][]{
//                {"LTC", "CRYPTO", 102.24579964169999, 1.5153401511783013},
                {"ETH", "CRYPTO", 417.48, 0.389},
//                {"BTC", "CRYPTO", 156.24, 0.008},
//                {"LTC", "CRYPTO", 146.21, 3.175},
        };
    }
//[main] 2022-06-17 12:34:39,329 INFO  -  ETH BUY MKT IOC qty=0.389 tQty= cQty=417.48 estPrice=$1,073.46 estTotal=$417.48
//[main] 2022-06-17 12:34:39,330 INFO  -  BTC BUY MKT IOC qty=0.008 tQty= cQty=156.24 estPrice=$20,418.15 estTotal=$156.24
//[main] 2022-06-17 12:34:39,330 INFO  -  LTC BUY MKT IOC qty=3.175 tQty= cQty=146.21 estPrice=$46.04 estTotal=$146.21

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

}
