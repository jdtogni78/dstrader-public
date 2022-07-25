package com.dotstar.dstrader.familyfund_dev;

import com.dotstar.dstrader.portfolio.exceptions.APIException;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.utils.HTTPUtils;
import com.ib.client.Types;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;

public class TestSetupAPIDev {
    @DataProvider(name="API")
    public Object[][] dpAPI() {
        return new Object[][]{
                //Name, CashTarget, CashReserveTarget, MinimumOrder, MaxSingleOrder, Rebalance, Stocks
                {"DU0000001", 0.15, 0.05, 100.0, 0.20, 90, 9,
                        new Object[][] {
                                {"SOXL", "STK", 0.12, 0.07},
                                {"ETH", "CRYPTO", 0.05, 0.025}}},
        };
    }
    // TODO: create missing fields on either portfolio or stocks

    @Test(dataProvider = "API") //, expectedExceptions = APIException.class
    public void testApi(
            String name,
            double cashTarget,
            double cashReserveTarget,
            double minimumOrder,
            double maxSingleOrder,
            int rebalancePeriod,
            int stockCount,
            Object[][] stocks
            )
            throws IOException, URISyntaxException, APIException, MissingSymbolException, ConfigurationException, CannotCreateStockInfo
    {
        _testAPI(name, cashTarget, cashReserveTarget, minimumOrder, maxSingleOrder, rebalancePeriod, stockCount, stocks);
    }

    @DataProvider(name="APIErrors")
    public Object[][] dpAPIErrors() {
        return new Object[][]{
                //Name, CashTarget, CashReserveTarget, MinimumOrder, MaxSingleOrder, Rebalance, Stocks
                {"acct2", 0.15, 0.05, 100.0, 0.20, 90, 1, null},
                {"acct3", 0.15, 0.05, 100.0, 0.20, 90, 1, null},
                {"acct4", 0.15, 0.05, 100.0, 0.20, 90, 1, null},
                {"acct5", 0.15, 0.05, 100.0, 0.20, 90, 1, null},
                {"acct6", 0.15, 0.05, 100.0, 0.20, 90, 1, new Object[][] {{"", "STK", 0.85, 1.0}}},
                {"acct7", 0.15, 0.05, 100.0, 0.20, 90, 1, new Object[][] {{"SOXL", "", 0.85, 1.0}}},
                {"acct8", 0.15, 0.05, 100.0, 0.20, 90, 1, new Object[][] {{"SOXL", "STK", -0.85, 1.0}}},
                {"acct9", 0.15, 0.05, 100.0, 0.20, 90, 1, new Object[][] {{"SOXL", "STK", 0.85, -1.0}}},
                {"acct10", 0.15, 0.05, 100.0, 0.20, 90, 1, new Object[][] {{"SOXL", "STK", 0.85, 0.31}}},
        };
    }

    @Test(dataProvider = "APIErrors", expectedExceptions = {ConfigurationException.class})
    public void testApiErrors(
            String name,
            double cashTarget,
            double cashReserveTarget,
            double minimumOrder,
            double maxSingleOrder,
            int rebalancePeriod,
            int stockCount,
            Object[][] stocks
    )
            throws Exception
    {
        try {
            _testAPI(name, cashTarget, cashReserveTarget, minimumOrder, maxSingleOrder, rebalancePeriod, stockCount, stocks);
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }
    }

    private void _testAPI(String name, double cashTarget, double cashReserveTarget, double minimumOrder, double maxSingleOrder, int rebalancePeriod, int stockCount, Object[][] stocks)
            throws IOException, URISyntaxException, APIException, MissingSymbolException, ConfigurationException, CannotCreateStockInfo
    {
        HTTPUtils.reload();
        HTTPUtils.properties.setProperty("familyfund.account_name", name);
        TradePortfolio tradePortfolioAPI = TradePortfolio.createAPIPortfolio();
        Assert.assertEquals(tradePortfolioAPI.getAccount_name(), name);
        Portfolio portfolio = Portfolio.createPortfolioFromAPI(tradePortfolioAPI);

        Assert.assertEquals(portfolio.getName(), "API_" + name);
        Assert.assertEquals(portfolio.getCashTarget(),              cashTarget);
        Assert.assertEquals(portfolio.getCashReserveTarget(),       cashReserveTarget);
        Assert.assertEquals(portfolio.getMinimumOrder(),            minimumOrder);
        Assert.assertEquals(portfolio.getMaxSingleOrder(),          maxSingleOrder);
        Assert.assertEquals(portfolio.getRunState().getRebalancePeriod(),           rebalancePeriod);
        Assert.assertEquals(portfolio.getStocks().size(),           stockCount);

        if (stocks != null) {
            for (Object[] stock : stocks) {
                StockInfo si = portfolio.getStockInfoBySymbol(String.valueOf(stock[0]));
                Assert.assertNotNull(si);
                Assert.assertEquals(si.getType(), Types.SecType.valueOf(String.valueOf(stock[1])));
                Assert.assertEquals(si.getTargetShare(), stock[2]);
                Assert.assertEquals(si.getDeviationTrigger(), stock[3]);
            }
        }
        HTTPUtils.reload();
    }
}
