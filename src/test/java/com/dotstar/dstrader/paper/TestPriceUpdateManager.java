package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.history.RebalanceHistoryManager;
import com.dotstar.dstrader.standalone.TestUtils;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.stream.Collectors;

@Test
public class TestPriceUpdateManager {
    private int timeout = 5*1000;

    public TestPriceUpdateManager() {
    }

    @DataProvider(name="noPrices")
    public Object[][] dpNoPrices() {
        return new Object[][]{
                //symb, datatype
        };
    }
    @Test(dataProvider = "noPrices")
    public void testFailedPrices(String symbol, String type)
            throws CannotCreateStockInfo, ConnectionException, MissingSymbolException, ConfigurationException {
        updateMissingPrices(symbol, type, false).disconnect();
    }

    @DataProvider(name="prices")
    public Object[][] dpPrices() {
        return new Object[][]{
                //symb, datatype
                {"IAU", "STK"},
                {"SPXL", "STK"},
                {"SOXL", "STK"},
                {"TECL", "STK"},
//                {"FTBFX","FUND"},
                {"IUSB", "STK"},
                {"TSLA", "STK"},
                {"IVV",  "STK"},
                {"VOO",  "STK"},
                {"SPY",  "STK"},
//                {"BTC", "CRYPTO"},
                {"BCH", "CRYPTO"},
                {"ETH", "CRYPTO"},
                {"LTC", "CRYPTO"},
        };
    }
    @Test(dataProvider = "prices") // TODO need to move away from singletons
    public void testPrices(String symbol, String type) throws Exception {
        IBWrapper ibWrapper = updateMissingPrices(symbol, type, true);
        new RebalanceHistoryManager(ibWrapper.getPortfolioManager()).findEarliestTrade();
        ibWrapper.disconnect();
    }

    private IBWrapper updateMissingPrices(String symbol, String type, boolean expected)
            throws CannotCreateStockInfo, ConnectionException, MissingSymbolException, ConfigurationException {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        StockInfo si = TestUtils.createStockInfo(portfolioManager, symbol, type);

        System.out.println(portfolioManager.getPortfolio().jsonStocks());

        for (int datatype = 1; datatype < 4; datatype++) {
            if (si.getPrice() == 0) {
                ibWrapper.reconnect();
                si.setId((int) (Math.random()*100));
                System.out.println("*** Trying " + datatype + " data");
                ibWrapper.mainClient().reqMarketDataType(datatype);

                portfolioManager.getPriceUpdateManager().startUpdateMissingPrices();

                PortfolioUtils.waitResponse(() -> si.getPrice() > 0, timeout);
                //Assert.assertEquals(portfolioManager.hasError(si.getId()), !expected);
            }
        }

        System.out.println(portfolioManager.getPortfolio().jsonStocks());
        System.out.println("si.getPriceInfo() = " + si.getPriceInfo().keySet().stream().map(String::valueOf).collect(Collectors.joining(",")));
        Assert.assertEquals(si.getPrice() > 0, expected, "has price");
        portfolioManager.getPortfolio().delete(si);
        return ibWrapper;
    }

}
