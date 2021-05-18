package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.*;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

import static java.lang.Thread.sleep;
import static java.time.temporal.ChronoUnit.DAYS;

@Test
public class TestIBUsage {
    private static final Logger log = LogManager.getLogger("TestIBUsage");

    SimpleWrapper wrapper;
    PortfolioManager portfolioManager;
    Object m_mutex = new Object();
    int timeout = 5*1000;
    private SimpleRebalanceStrategy am;

    @BeforeMethod
    public void setup() {
        wrapper = SimpleWrapper.mainWrapper();
        try {
            portfolioManager = new PortfolioManager();
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }
        am = portfolioManager.getAdjustmentManager();

        wrapper.connect();
        Assert.assertTrue(SimpleWrapper.mainClient().isConnected(), "Is connected");
        System.out.println("Connected");
    }

    public void testUpdateAccountList() {
        wrapper.client().reqManagedAccts();
        PortfolioUtils.waitResponse(() -> {return portfolioManager.accountManager().getAccount() != null;},timeout);
        Assert.assertNotNull(portfolioManager.accountManager().getAccount());
    }

    public void testUpdateCurrentAccount() {
        testUpdateAccountList();
        portfolioManager.accountManager().startUpdateCurrentAccount();

        PortfolioUtils.waitResponse(() -> {return portfolioManager.accountManager().isAccountComplete();}, timeout);
        portfolioManager.accountManager().stopUpdateCurrentAccount();

        Assert.assertTrue(portfolioManager.accountManager().isAccountComplete(), "isAccountComplete");
        System.out.println(portfolioManager.getPortfolio().jsonStocks());
    }

//    public void testUpdatePositions() {
//        //testUpdateAccountList();
//        portfolio.updateCurrentPositions();
//
//        PortfolioUtils.waitResponse(() -> {return portfolio.accountManager().isAccountComplete();},timeout);
//        Assert.assertTrue(portfolio.accountManager().isAccountComplete());
//    }

    @DataProvider(name="noPrices")
    public Object[][] dpNoPrices() {
        return new Object[][]{
                //symb, datatype
        };
    }
    @Test(dataProvider = "noPrices")
    public void testFailedPrices(String symbol, String type) throws CannotCreateStockInfo {
        updateMissingPrices(symbol, type, false);
    }

    @DataProvider(name="prices")
    public Object[][] dpPrices() {
        return new Object[][]{
                //symb, datatype
                {"IAU", "STK"},
                {"SPXL", "STK"},
                {"SOXL", "STK"},
                {"TECL", "STK"},
                {"FTBFX","FUND"},
                {"TSLA", "STK"},
                {"IVV",  "STK"},
                {"VOO",  "STK"},
                {"SPY",  "STK"},
                {"GBTC", "STK"}, // (PINK)- Grayscale Bitcoin Investment Trust
                {"BCHG", "STK"}, // (PINK)- Grayscale Bitcoin Cash Trust
                {"ETHE", "STK"}, // (PINK)- Grayscale Ethereum Trust
                {"GDLC", "STK"}, // (PINK)- Grayscale Digital Large Cap Fund
                {"LTCN", "STK"}, // (PINK)- Grayscale Litecoin Trust
        };
    }
    @Test(dataProvider = "prices")
    public void testPrices(String symbol, String type) throws Exception {
        updateMissingPrices(symbol, type, true);
        portfolioManager.getHistoryManager().findEarliestTrade();
    }

//    @Test(dataProvider = "prices")
//    public void testHeadTimestamp(String symbol, String type) throws Exception {
//        StockInfo stockInfo = TestUtils.createStockInfo(symbol, type);
//        Assert.assertNull(stockInfo.getHeadTimestamp());
//        portfolioManager.getHistoryManager().findEarliestTrade();
//        log.info(stockInfo.getHeadTimestamp());
//        Assert.assertNotNull(stockInfo.getHeadTimestamp());
//    }

    private void updateMissingPrices(String symbol, String type, boolean expected) throws CannotCreateStockInfo {
        StockInfo si = TestUtils.createStockInfo(symbol, type);

        System.out.println(portfolioManager.getPortfolio().jsonStocks());

        for (int datatype = 1; datatype < 4; datatype++) {
            if (si.getPrice() == 0) {
                si.setId((int) (Math.random()*100));
                System.out.println("*** Trying " + datatype + " data");
                SimpleWrapper.mainClient().reqMarketDataType(datatype);

                portfolioManager.priceUpdateManager().startUpdateMissingPrices();

                PortfolioUtils.waitResponse(() -> {return si.getPrice() > 0;}, timeout);
                //Assert.assertEquals(portfolioManager.hasError(si.getId()), !expected);
            }
        }

        System.out.println(portfolioManager.getPortfolio().jsonStocks());
        System.out.println("si.getPriceInfo() = " + si.getPriceInfo().keySet().stream().map(String::valueOf).collect(Collectors.joining(",")));
        Assert.assertEquals(si.getPrice() > 0, expected, "has price");
        portfolioManager.getPortfolio().delete(si);
    }

    public void testDate () {
        String d = "20181025  16:00:00";
        LocalDate date = LocalDate.parse(d,PortfolioUtils.dateTimeFormatter);
        System.out.println("date = " + date);

        String d2 = "20181025";
        LocalDate date2 = LocalDate.parse(d2, PortfolioUtils.dateNumbersOnlyFormatter);
    }


    @DataProvider(name="prices2018")
    public Object[][] dpPrices2018() {
        return new Object[][]{
                //symb, datatype
                {"IAU",   "STK"},
                {"SPXL",  "STK"},
                {"SOXL",  "STK"},
                {"TECL",  "STK"},
                {"IVV",   "STK"},
                {"SPY",   "STK"},
                {"FTBFX", "FUND"}, // No security definition has been found for the request
//                {"TSLA"}, // No market data permissions for ISLAND STK-
//                {"GBTC"}, // (PINK)- Grayscale Bitcoin Investment Trust //No market data permissions for ARCAEDGE STK-
//                {"BCHG"}, // (PINK)- Grayscale Bitcoin Cash Trust
//                {"ETHE"}, // (PINK)- Grayscale Ethereum Trust
//                {"GDLC"}, // (PINK)- Grayscale Digital Large Cap Fund
//                {"LTCN"}, // (PINK)- Grayscale Litecoin Trust
        };
    }
    @Test(dataProvider = "prices2018")
    public void testHistoricalData2018(String symbol, String type) {
        try {
            portfolioManager = new PortfolioManager();
            TestUtils.createStockInfo(symbol, type);
//            portfolioManager.makeMain();
            LocalDateTime when = LocalDate.parse("2018-10-30").atTime(10,0);
            portfolioManager.getHistoryManager().fetchHistory(when, 5);
            Assert.assertTrue(portfolioManager.getHistoryManager().isHistoryUpdated());
            System.out.println(portfolioManager.getHistoryManager().jsonStringPriceCache());
            // we expect 4 as start was a tue, so no data for sat
            Assert.assertEquals(PriceCache.mainCache().getHistorySize(symbol, when, when.plusDays(5)), 4);
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }
    }

    @DataProvider(name="noHistPrices")
    public Object[][] dpNoHistPrices() {
        return new Object[][]{
                //symb, datatype
        };
    }
    @Test(dataProvider = "noHistPrices")
    public void testFailedHistPrices(String symbol) {
//        Assert.fail("NEED IMPLEMENTATION");
    }

//[Thread-3] DEBUG HistoryManager  - headTimestamp100 SPXL 20120629  13:30:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp101 SOXL 20100311  09:00:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp102 TECL 20081217  14:30:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp103 IAU 20050128  14:30:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp105 ETHE 20190626  13:30:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp106 LTCN 20200821  13:30:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp107 BCHG 20200821  13:30:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp108 FTBFX 20031202  20:59:00
//[Thread-3] DEBUG HistoryManager  - headTimestamp109 FIPDX 20120517  19:59:00
    @DataProvider(name="histPrices")
    public Object[][] dpHistPrices() {
        return new Object[][]{
                //symb, datatype
                {"SPY", "STK",   "1993-01-29", "1993-07-01", 107},
                {"SPY", "STK",   "1993-07-01", "1994-01-01", 128},
                {"TECL", "STK",  "2010-01-01", "2010-01-05",   2},
                {"SPXL", "STK",  "2008-01-01", "2009-01-01",  38},
                {"SOXL", "STK",  "2010-01-01", "2010-07-01",  79},
                {"SOXL", "STK",  "2010-07-01", "2011-01-01", 128},
                {"TECL", "STK",  "2008-01-01", "2009-01-01",  10},
                {"IAU",  "STK",  "2005-01-01", "2005-07-01", 108},
                {"IAU",  "STK",  "2005-07-01", "2006-01-01", 127},
                {"FTBFX","FUND", "2003-01-01", "2004-01-01",  21},
        };
    }
//                {"GBTC", "STK", "2017-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Bitcoin Investment Trust
//                {"BCHG", "STK", "2020-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Bitcoin Cash Trust
//                {"ETHE", "STK", "2018-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Ethereum Trust
//                {"LTCN", "STK", "2020-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Litecoin Trust
//                {"IVV", "STK",  "2000-05-09", "2001-01-01", 156},


    @Test(dataProvider = "histPrices")
    public void testHistPrices(String symbol, String type, String start, String end, int historySize) throws Exception {
        Types.SecType tp = Types.SecType.valueOf(type);
        StockInfo stockInfo = StockInfo.builder().symbol(symbol).type(tp).build();
        stockInfo.afterLoad();
        portfolioManager.getPortfolio().add(stockInfo);
        LocalDateTime startDate = LocalDate.parse(start).atTime(10,0);
        LocalDateTime endDate   = LocalDate.parse(end).atTime(10,0);
        HistoryManager historyManager = portfolioManager.getHistoryManager();
        PriceCache.mainCache().clear();

        historyManager.setTimeout(2*1000);
        historyManager.setRetries(15);

        historyManager.fetchHistory(startDate, (int) DAYS.between(startDate, endDate));
        int count = PriceCache.mainCache().getHistorySize(symbol, startDate, endDate);
        Assert.assertEquals(count, historySize);
//        portfolioManager.getPortfolio().delete(stockInfo);
    }

//    public void testCancelALl() {
//        SimpleWrapper.mainClient().reqGlobalCancel();
//    }

    // TODO Fix
    public void testOrderStatus() {
        try {
            OrderStatusController.getMain().updateOpenOrders();
            System.out.println(PortfolioUtils.jsonString(OrderStatusController.getMain().getOrderUpdates()));
            Assert.assertFalse(OrderStatusController.getMain().hasOpenOrders(), "has open orders");
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail("Exception as no updates");
        }
    }

}
