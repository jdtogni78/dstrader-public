package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.*;
import com.ib.client.EClientSocket;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;

import static java.lang.Thread.sleep;

@Test
public class TestIBUsage {
    SimpleWrapper wrapper;
    Portfolio portfolio;
    PortfolioManager portfolioManager;
    Object m_mutex = new Object();
    int timeout = 5*1000;
    private AdjustmentManager am;

    @BeforeClass
    public void setup() {
        wrapper = new SimpleWrapper();
        try {
            portfolioManager = new PortfolioManager();
            portfolio = portfolioManager.getPortfolio();
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }
        am = portfolioManager.getAdjustmentManager();

        wrapper.connect();
        Assert.assertTrue(client().isConnected(), "Is connected");
        System.out.println("Connected");
    }

    public EClientSocket client() { return wrapper.client(); }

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
        System.out.println(portfolio.jsonStocks());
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
    public void testFailedPrices(String symbol) {
        updateMissingPrices(symbol, false);
    }

    @DataProvider(name="prices")
    public Object[][] dpPrices() {
        return new Object[][]{
                //symb, datatype
                {"IAU"},
                {"SPXL"},
                {"SOXL"},
                {"TECL"},
                {"FBND"},
                {"TSLA"},
                {"IVV"},
                {"GBTC"}, // (PINK)- Grayscale Bitcoin Investment Trust
                {"BCHG"}, // (PINK)- Grayscale Bitcoin Cash Trust
                {"ETHE"}, // (PINK)- Grayscale Ethereum Trust
                {"GDLC"}, // (PINK)- Grayscale Digital Large Cap Fund
                {"LTCN"}, // (PINK)- Grayscale Litecoin Trust
        };
    }
    @Test(dataProvider = "prices")
    public void testPrices(String symbol) {
        updateMissingPrices(symbol, true);
    }

    public void updateMissingPrices(String symbol, boolean expected) {
        portfolio.getStocks().clear();
        StockInfo si = StockInfo.builder()
                .symbol(symbol)
                .build().StockContract(symbol);
        portfolio.add(si);

        System.out.println(portfolio.jsonStocks());

        for (int datatype = 1; datatype < 4; datatype++) {
            if (si.getPrice() == 0) {
                si.setId((int) (Math.random()*100));
                System.out.println("*** Trying " + datatype + " data");
                client().reqMarketDataType(datatype);

                portfolioManager.priceUpdateManager().startUpdateMissingPrices();

                PortfolioUtils.waitResponse(() -> {return si.getPrice() > 0;}, timeout);
                //Assert.assertEquals(portfolioManager.hasError(si.getId()), !expected);
            }
        }

        System.out.println(portfolio.jsonStocks());
        Assert.assertEquals(si.getPrice() > 0, expected, "has price");
        portfolio.delete(si);
    }

    public void testOrderStatus() {
        try {
            am.updateOpenOrders();
            System.out.println(am.jsonOpenOrders());
            Assert.assertFalse(am.hasOpenOrders(), "has open orders");
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail("Exception as no updates");
        }
    }

    public void testDate () {
        String d = "20181025 16:00:00";
        LocalDate date = LocalDate.from(PortfolioUtils.dateTimeFormatter.parse(d));
        System.out.println("date = " + date);

        String d2 = "20181025";
        LocalDate date2 = LocalDate.from(PortfolioUtils.dateFormatter.parse(d2));
    }

    public void testHistoricalData() {
        try {
            portfolioManager = new PortfolioManager("portfolio1.json");
//            portfolioManager.makeMain();
            LocalDate when = LocalDate.parse("2018-10-30");
            portfolioManager.getHistoryManager().fetchHistory(when, 5);
            Assert.assertTrue(portfolioManager.getHistoryManager().isHistoryUpdated());
            System.out.println(portfolioManager.getHistoryManager().jsonStringPriceCache());
            Assert.assertEquals(portfolioManager.getHistoryManager().getPriceCache().size(), 5);
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }
    }
}
