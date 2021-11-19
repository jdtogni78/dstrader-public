package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.standalone.TestUtils;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.stream.Collectors;

@Test
public class TestPriceUpdateManager {
    private final IBWrapper ibWrapper;
    private final PortfolioManager portfolioManager;
    private int timeout = 5*1000;

    public TestPriceUpdateManager() {
        ibWrapper = new IBWrapper();
        portfolioManager = ibWrapper.getPortfolioManager();
    }

    @DataProvider(name="noPrices")
    public Object[][] dpNoPrices() {
        return new Object[][]{
                //symb, datatype
        };
    }
    @Test(dataProvider = "noPrices")
    public void testFailedPrices(String symbol, String type) throws CannotCreateStockInfo, ConnectionException {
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
                {"BTC", "CRYPTO"},
                {"BCH", "CRYPTO"},
                {"ETH", "CRYPTO"},
                {"LTC", "CRYPTO"},
        };
    }
    @Test(dataProvider = "prices", enabled = false) // TODO need to move away from singletons
    public void testPrices(String symbol, String type) throws Exception {
        updateMissingPrices(symbol, type, true);
        portfolioManager.getHistoryManager().findEarliestTrade();
    }


    private void updateMissingPrices(String symbol, String type, boolean expected)
            throws CannotCreateStockInfo, ConnectionException {
        StockInfo si = TestUtils.createStockInfo(portfolioManager, symbol, type);

        System.out.println(portfolioManager.getPortfolio().jsonStocks());

        for (int datatype = 1; datatype < 4; datatype++) {
            if (si.getPrice() == 0) {
                ibWrapper.reconnect();
                si.setId((int) (Math.random()*100));
                System.out.println("*** Trying " + datatype + " data");
                ibWrapper.mainClient().reqMarketDataType(datatype);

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

}
