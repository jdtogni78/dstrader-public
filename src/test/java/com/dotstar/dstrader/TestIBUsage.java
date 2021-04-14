package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.AdjustmentManager;
import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import com.ib.client.EClientSocket;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static java.lang.Thread.sleep;

@Test
public class TestIBUsage {
    SimpleWrapper wrapper;
    Portfolio portfolio;
    Object m_mutex = new Object();
    int timeout = 5*1000;
    private AdjustmentManager am;

    @BeforeClass
    public void setup() {
        wrapper = new SimpleWrapper();
        try {
            portfolio = new Portfolio();
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }
        am = new AdjustmentManager(portfolio);

        wrapper.connect();
        Assert.assertTrue(client().isConnected(), "Is connected");
        System.out.println("Connected");
    }

    public EClientSocket client() { return wrapper.client(); }

    public void testUpdateAccountList() {
        wrapper.client().reqManagedAccts();
        PortfolioUtils.waitResponse(() -> {return portfolio.accountManager().getAccount() != null;},timeout);
        Assert.assertNotNull(portfolio.accountManager().getAccount());
    }

    public void testUpdateCurrentAccount() {
        testUpdateAccountList();
        portfolio.accountManager().startUpdateCurrentAccount();

        PortfolioUtils.waitResponse(() -> {return portfolio.accountManager().isAccountComplete();}, timeout);
        portfolio.accountManager().stopUpdateCurrentAccount();

        Assert.assertTrue(portfolio.accountManager().isAccountComplete(), "isAccountComplete");
        System.out.println(portfolio.jsonStocks());
    }

//    public void testUpdatePositions() {
//        //testUpdateAccountList();
//        portfolio.updateCurrentPositions();
//
//        PortfolioUtils.waitResponse(() -> {return portfolio.accountManager().isAccountComplete();},timeout);
//        Assert.assertTrue(portfolio.accountManager().isAccountComplete());
//    }

    @DataProvider(name="prices")
    public Object[][] dpPrices() {
        return new Object[][]{
                //symb, datatype
                {"IAU"},
                {"SPXL"},
                {"SOXL"},
                {"TECL"},
//                {"IDTPN"},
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
    public void testUpdateMissingPrices(String symbol) {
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

                portfolio.priceUpdateManager().startUpdateMissingPrices();

                PortfolioUtils.waitResponse(() -> {return si.getPrice() > 0;}, timeout);
                Assert.assertFalse(portfolio.hasError(si.getId()));
            }
        }

        System.out.println(portfolio.jsonStocks());
        Assert.assertTrue(si.getPrice() > 0, "has price");
        portfolio.delete(si);
    }

    public void testOrderStatus() {
        try {
            am.updateOpenOrders();
            System.out.println(am.jsonOpenOrders());
            Assert.assertFalse(am.haveOpenOrders(), "has open orders");
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail("Exception as no updates");
        }
    }

    public void testHistoricalData() {
        try {
            portfolio = Portfolio.createPortfolio("portfolio1.json");
            portfolio.makeMain();
            LocalDateTime when = LocalDateTime.parse("2018-10-30T16:00:00");
            portfolio.getHistoryManager().updateHistory(when);
            Assert.assertTrue(portfolio.getHistoryManager().isHistoryUpdated());
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }
    }
}
