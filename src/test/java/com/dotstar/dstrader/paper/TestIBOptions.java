package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.OptionsListener;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.history.RebalanceHistoryManager;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.standalone.TestUtils;
import lombok.extern.log4j.Log4j2;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Log4j2
@Test()
public class TestIBOptions {

    private IBWrapper setup() {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.port = IBWrapper.ib_paper_port;
        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Is connected");
        System.out.println("Connected");
        return ibWrapper;
    }


    @DataProvider(name="prices")
    public Object[][] dpPrices() {
        return new Object[][]{
                //symb, datatype
//                {"IAU", "STK"},
//                {"SPXL", "STK"},
//                {"SOXL", "STK"},
//                {"TECL", "STK"},
////                {"FTBFX","FUND"},
//                {"IUSB", "STK"},
//                {"TSLA", "STK"},
//                {"IVV",  "STK"},
//                {"VOO",  "STK"},
                {"SPY",  "STK"},
//                {"GBTC", "STK"}, // (PINK)- Grayscale Bitcoin Investment Trust
//                {"BCHG", "STK"}, // (PINK)- Grayscale Bitcoin Cash Trust
//                {"ETHE", "STK"}, // (PINK)- Grayscale Ethereum Trust
//                {"GDLC", "STK"}, // (PINK)- Grayscale Digital Large Cap Fund
//                {"LTCN", "STK"}, // (PINK)- Grayscale Litecoin Trust
        };
    }

    @Test(dataProvider = "prices")
    public void testOptions(String symbol, String type) throws Exception {
        IBWrapper ibWrapper = setup();
        PriceCache mainCache = PriceCache.mainCache();
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        RebalanceHistoryManager historyManager = new RebalanceHistoryManager(portfolioManager);
        StockInfo stockInfo = TestUtils.createStockInfo(portfolioManager, symbol, type);

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");
        LocalDate date = LocalDate.parse("2024-03-13");
        LocalDate optDate = date.plusDays(180);

        Double price = mainCache.get(date.atTime(10, 00), symbol);
        if (price == null) price = 100.0;
        historyManager.findOptions(price, optDate.format(formatter), true);
        log.info(stockInfo.getHeadTimestamp());
//        Assert.assertNotNull(stockInfo.getHeadTimestamp());
    }


//    @DataProvider(name="prices2018")
//    public Object[][] dpPrices2018() {
//        return new Object[][]{
//                //symb, datatype
//                {"IAU",   "STK", 3},
//                {"SPXL",  "STK", 3},
//                {"SOXL",  "STK", 3},
//                {"TECL",  "STK", 3},
//                {"IVV",   "STK", 3},
//                {"SPY",   "STK", 3},
//                {"FTBFX", "FUND", 3}, // No security definition has been found for the request
//                {"IUSB",  "STK", 3}, // No security definition has been found for the request
////                {"BTC", "CRYPTO", 3}, // Historical Market Data Service error message:HMDS query returned no data: BTC.USD@PAXOS Trades
////                {"BCH", "CRYPTO", 3},
////                {"ETH", "CRYPTO", 3},
////                {"LTC", "CRYPTO", 3},
//        };
//    }
//    @Test(dataProvider = "prices2018")
//    public void testHistoricalData2018(String symbol, String type, int days) {
//        try {
//            IBWrapper ibWrapper = setup();
//            PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
//            TestUtils.createStockInfo(portfolioManager, symbol, type);
////            portfolioManager.makeMain();
//            LocalDateTime when = LocalDate.parse("2018-10-30").atTime(10,0);
//            SimulatedHistoryManager hm = new RebalanceHistoryManager(portfolioManager);
//            hm.fetchHistory(when, 5);
//            Assert.assertTrue(hm.isHistoryUpdated());
//            System.out.println(hm.jsonStringPriceCache());
//            // we expect 4 as start was a tue, so no data for sat
//            Assert.assertEquals(PriceCache.mainCache().getHistorySize(symbol, when, when.plusDays(5)), days);
//            ibWrapper.disconnect();
//        } catch (Exception e) {
//            e.printStackTrace();
//            Assert.fail();
//        }
//    }
//
//    @DataProvider(name="noHistPrices")
//    public Object[][] dpNoHistPrices() {
//        return new Object[][]{
//                //symb, datatype
//        };
//    }
//    @Test(dataProvider = "noHistPrices")
//    public void testFailedHistPrices(String symbol) {
////        Assert.fail("NEED IMPLEMENTATION");
//    }
//
////[Thread-3] DEBUG HistoryManager  - headTimestamp100 SPXL 20120629  13:30:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp101 SOXL 20100311  09:00:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp102 TECL 20081217  14:30:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp103 IAU 20050128  14:30:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp105 ETHE 20190626  13:30:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp106 LTCN 20200821  13:30:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp107 BCHG 20200821  13:30:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp108 FTBFX 20031202  20:59:00
////[Thread-3] DEBUG HistoryManager  - headTimestamp109 FIPDX 20120517  19:59:00
//
////    public void testCancelALl() {
////        IBWrapper.mainClient().reqGlobalCancel();
////    }
//
//    // TODO Fix
//    public void testOrderStatus() {
//        try {
//            IBWrapper ibWrapper = setup();
//            OrderStatusController osc = ibWrapper.getOrderStatusController();
//            osc.updateOpenOrders();
//            System.out.println(PortfolioUtils.jsonString(osc.getOrderUpdates()));
//            Assert.assertFalse(osc.hasOpenOrders(), "has open orders");
//            ibWrapper.disconnect();
//        } catch (Exception e) {
//            e.printStackTrace();
//            Assert.fail("Exception as no updates");
//        }
//    }

}
