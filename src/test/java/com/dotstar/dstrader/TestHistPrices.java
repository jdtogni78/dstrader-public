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

    @DataProvider(name="histPrices")
    public Object[][] dpHistPrices() {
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
                {"BTC", "CRYPTO", "2021-11-15", "2021-11-17", 3},
//                {"ETH", "CRYPTO", "2021-11-15", "2021-11-17", 3},
//                {"LTC", "CRYPTO", "2021-11-15", "2021-11-17", 3},
//                {"BCH", "CRYPTO", "2021-11-15", "2021-11-17", 3},
        };
    }
//                {"GBTC", "STK", "2017-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Bitcoin Investment Trust
//                {"BCHG", "STK", "2020-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Bitcoin Cash Trust
//                {"ETHE", "STK", "2018-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Ethereum Trust
//                {"LTCN", "STK", "2020-01-01", "2021-01-01", 365}, // (PINK)- Grayscale Litecoin Trust
//                {"IVV", "STK",  "2000-05-09", "2001-01-01", 156},


    @Test(dataProvider = "histPrices")
    public void testHistPrices(String symbol, String type, String start, String end, int historySize) throws Exception {
        PortfolioManager portfolioManager = null;
        IBWrapper ibWrapper = null;
        try {
            ibWrapper = new IBWrapper();
            portfolioManager = new PortfolioManager(ibWrapper);
        } catch (Exception e) {
            e.printStackTrace();
            Assert.fail();
        }

        ibWrapper.port = IBWrapper.ib_paper_port;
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
