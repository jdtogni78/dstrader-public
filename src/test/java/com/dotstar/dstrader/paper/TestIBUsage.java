package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.standalone.TestUtils;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Test(enabled = true)
public class TestIBUsage {
    private static final Logger log = LogManager.getLogger("TestIBUsage");

    PortfolioManager portfolioManager;
    private IBWrapper ibWrapper;

    @BeforeMethod
    public void setup() {
        try {
            ibWrapper = new IBWrapper();
            portfolioManager = ibWrapper.getPortfolioManager();
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }

        ibWrapper.port = IBWrapper.tws_live_port;
        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Is connected");
        System.out.println("Connected");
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

    @Test(dataProvider = "prices", enabled = false)
    public void testHeadTimestamp(String symbol, String type) throws Exception {
        StockInfo stockInfo = TestUtils.createStockInfo(portfolioManager, symbol, type);
        Assert.assertNull(stockInfo.getHeadTimestamp());
        portfolioManager.getHistoryManager().findEarliestTrade();
        log.info(stockInfo.getHeadTimestamp());
        Assert.assertNotNull(stockInfo.getHeadTimestamp());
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
                {"IAU",   "STK", 3},
                {"SPXL",  "STK", 3},
                {"SOXL",  "STK", 3},
                {"TECL",  "STK", 3},
                {"IVV",   "STK", 3},
                {"SPY",   "STK", 3},
                {"FTBFX", "FUND", 3}, // No security definition has been found for the request
//                {"TSLA"}, // No market data permissions for ISLAND STK-
//                {"BTC", "CRYPTO", 3}, // Historical Market Data Service error message:HMDS query returned no data: BTC.USD@PAXOS Trades
//                {"BCH", "CRYPTO", 3},
//                {"ETH", "CRYPTO", 3},
//                {"LTC", "CRYPTO", 3},
        };
    }
    @Test(dataProvider = "prices2018")
    public void testHistoricalData2018(String symbol, String type, int days) {
        try {
            portfolioManager = ibWrapper.getPortfolioManager();
            TestUtils.createStockInfo(portfolioManager, symbol, type);
//            portfolioManager.makeMain();
            LocalDateTime when = LocalDate.parse("2018-10-30").atTime(10,0);
            portfolioManager.getHistoryManager().fetchHistory(when, 5);
            Assert.assertTrue(portfolioManager.getHistoryManager().isHistoryUpdated());
            System.out.println(portfolioManager.getHistoryManager().jsonStringPriceCache());
            // we expect 4 as start was a tue, so no data for sat
            Assert.assertEquals(PriceCache.mainCache().getHistorySize(symbol, when, when.plusDays(5)), days);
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

//    public void testCancelALl() {
//        IBWrapper.mainClient().reqGlobalCancel();
//    }

    @Test(enabled = false)
    public void testAccountUpdate() throws RunnableException {
        // TEST GETTING REAL DATA
        portfolioManager.accountManager().updateCurrentAccount();
    }

    // TODO Fix
    public void testOrderStatus() {
        try {
            OrderStatusController osc = ibWrapper.getOrderStatusController();
            osc.updateOpenOrders();
            System.out.println(PortfolioUtils.jsonString(osc.getOrderUpdates()));
            Assert.assertFalse(osc.hasOpenOrders(), "has open orders");
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail("Exception as no updates");
        }
    }

}
