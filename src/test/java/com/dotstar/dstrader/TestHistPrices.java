package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Types;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static java.time.temporal.ChronoUnit.DAYS;

@Test
public class TestHistPrices {
    private static final Logger log = LogManager.getLogger("TestIBUsage");

    @DataProvider(name="histPricesPaper")
    public Object[][] dpHistPricesPaper() {
        return new Object[][]{
                //symb, datatype
//                {"SPY", "STK",   "1993-01-29", "1993-07-01", 107},
//                {"SPY", "STK",   "1993-07-01", "1994-01-01", 128},
                {"SPY", "STK",   "1993-01-29", "1993-07-01", 106},
                {"SPY", "STK",   "1993-07-01", "1994-01-01", 127},
                {"TECL", "STK",  "2010-01-01", "2010-01-05",   2},
                {"SPXL", "STK",  "2008-01-01", "2009-01-01",  38},
                {"SOXL", "STK",  "2010-01-01", "2010-07-01",  79},
                {"SOXL", "STK",  "2010-07-01", "2011-01-01", 127},
                {"TECL", "STK",  "2008-01-01", "2009-01-01",  10},
                {"IAU",  "STK",  "2005-01-01", "2005-07-01", 108},
                {"IAU",  "STK",  "2005-07-01", "2006-01-01", 126},
                {"FTBFX","FUND", "2003-01-01", "2004-01-01",  21},
                {"BTC", "CRYPTO", "2021-11-15", "2021-11-17", 2},
                {"ETH", "CRYPTO", "2021-11-15", "2021-11-17", 2},
                {"LTC", "CRYPTO", "2021-11-15", "2021-11-17", 2},
                {"BCH", "CRYPTO", "2021-11-15", "2021-11-17", 2}, // Your API version does not support fractional size rules. Please upgrade to a minimum version 163.
        };
    }


    @Test(dataProvider = "histPricesPaper")
    public void testHistPricesPaper(String symbol, String type, String start, String end, int historySize) throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.port = IBWrapper.ib_paper_port;
        histPricesPaper(ibWrapper, symbol, type, start, end, historySize);
    }

    @DataProvider(name="histPricesLive")
    public Object[][] dpHistPricesLive() {
        return new Object[][]{
                //symb, datatype, NEED v100
                {"FTBFX","FUND", "2003-01-01", "2004-01-01",  21},
                {"BTC", "CRYPTO", "2021-11-15", "2021-11-17", 2},
                {"ETH", "CRYPTO", "2021-11-15", "2021-11-17", 2},
                {"LTC", "CRYPTO", "2021-11-15", "2021-11-17", 2},
                {"BCH", "CRYPTO", "2021-11-15", "2021-11-17", 2}, // Your API version does not support fractional size rules. Please upgrade to a minimum version 163.
//                {"IVV", "STK",  "2000-05-09", "2001-01-01", 156}, // No market data permissions for NYSE STK
        };
    }


    @Test(dataProvider = "histPricesLive")
    public void testHistPricesLive(String symbol, String type, String start, String end, int historySize) throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.port = IBWrapper.tws_live_port;
        histPricesPaper(ibWrapper, symbol, type, start, end, historySize);
    }

    public void histPricesPaper(IBWrapper ibWrapper, String symbol, String type, String start, String end, int historySize) throws Exception {
        PortfolioManager portfolioManager = null;
        try {
            portfolioManager = new PortfolioManager(ibWrapper);
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }

        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Is connected");
        System.out.println("Connected");

        Types.SecType tp = Types.SecType.valueOf(type);
        StockInfo stockInfo = StockInfo.builder().symbol(symbol).type(tp).build();
        stockInfo.afterLoad();
        portfolioManager.getPortfolio().add(stockInfo);
        LocalDateTime startDate = LocalDate.parse(start).atTime(10,0);
        LocalDateTime endDate   = LocalDate.parse(end).atTime(10,0);
        HistoryManager historyManager = portfolioManager.getHistoryManager();
        PriceCache.mainCache().clear();

        historyManager.setTimeout(2*1000);
        historyManager.setRetries(5);

        historyManager.fetchHistory(startDate, (int) DAYS.between(startDate, endDate));
        int count = PriceCache.mainCache().getHistorySize(symbol, startDate, endDate);
        Assert.assertEquals(count, historySize);
//        portfolioManager.getPortfolio().delete(stockInfo);
    }

}
