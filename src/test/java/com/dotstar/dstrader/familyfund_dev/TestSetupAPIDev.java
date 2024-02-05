package com.dotstar.dstrader.familyfund_dev;

import com.dotstar.dstrader.portfolio.exceptions.APIException;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.utils.HTTPUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Types;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;

public class TestSetupAPIDev {
    @DataProvider(name = "API")
    public Object[][] dpAPI() {
        return new Object[][]{
                //Name, CashTarget, CashReserveTarget, MinimumOrder, MaxSingleOrder, Rebalance, Stocks
                {"DU0000001", 0.51, 0.05, 100.0, 0.25, 90, "STD", "FFFidelity", 6,
                        new Object[][]{{"SOXL", "STK", 0.12, 0.07}, {"ETH", "CRYPTO", 0.05, 0.025}}},
                {"acct2",     0.49, 0.05, 100.0, 0.20, 90, "STD", "FFIB", 2,
                        new Object[][]{{"SOXL", "STK", 0.25, 0.07}, {"TECL", "STK", 0.26, 0.07}}},
                {"acct2_max", 0.49, 0.05, 100.0, 0.20, 90, "MAX", "FFFidelity", 2,
                        new Object[][]{{"SOXL", "STK", 0.25, 0.07}, {"TECL", "STK", 0.26, 0.07}}},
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
            String mode,
            String source,
            int stockCount,
            Object[][] stocks
    )
            throws IOException, URISyntaxException, APIException, MissingSymbolException, ConfigurationException,
            CannotCreateStockInfo {
        _testAPI(name, cashTarget, cashReserveTarget, minimumOrder, maxSingleOrder, rebalancePeriod, mode, source,
                stockCount, stocks);
    }

    @DataProvider(name = "APIErrors")
    public Object[][] dpAPIErrors() {
        return new Object[][]{
                //Name, CashTarget, CashReserveTarget, MinimumOrder, MaxSingleOrder, Rebalance, Stocks
                {"acct999", 0.49, 0.05, 100.0, 0.20, 90, "STD", 2, null, "not found"},
                {"acct3", 0.15, 0.05, 100.0, 0.20, 90, "STD", 1, null, "maxSingleOrder cannot be zero or negative"},
                {"acct4", 0.15, 0.05, 100.0, 0.20, 90, "STD", 1, null, "minimumOrder cannot be zero or negative"},
                {"acct5", 0.15, 0.05, 100.0, 0.20, 90, "STD", 1, null, "rebalance period cannot be less than 1 week"},
                {"acct6", 0.15, 0.05, 100.0, 0.20, 90, "STD", 1, null, "Invalid symbol"},
                {"acct7", 0.15, 0.05, 100.0, 0.20, 90, "STD", 1, null, "No enum constant com.ib.client.Types.SecType"},
                {"acct8", 0.15, 0.05, 100.0, 0.20, 90, "STD", 1, null, "targetShare cannot be zero or negative"},
                {"acct9", 0.15, 0.05, 100.0, 0.20, 90, "STD", 1, null, "deviationTrigger cannot be zero or negative"},
                {"acct10", 0.15, 0.05, 100.0, 0.20, 90, "MAX", 1, new Object[][]{{"AAA", "STK", 0.85, 0.31}}, "deviationTrigger (1.0) cannot be more than targetShare"},
        };
    }

    @Test(dataProvider = "APIErrors", expectedExceptions = {ConfigurationException.class, APIException.class})
    public void testApiErrors(
            String name,
            double cashTarget, double cashReserveTarget, double minimumOrder, double maxSingleOrder,
            int rebalancePeriod, String mode, int stockCount, Object[][] stocks,
            String msg
    )
            throws Exception {
        try {
            _testAPI(name, cashTarget, cashReserveTarget, minimumOrder, maxSingleOrder, rebalancePeriod, mode,
                    null, stockCount, stocks);
        } catch (Exception e) {
            e.printStackTrace();
            Assert.assertTrue(e.getMessage().contains(msg));
            throw e;
        }
    }

    private void _testAPI(String name, double cashTarget, double cashReserveTarget, double minimumOrder,
                          double maxSingleOrder, int rebalancePeriod, String mode, String source, int stockCount,
                          Object[][] stocks)
            throws IOException, URISyntaxException, APIException, MissingSymbolException, ConfigurationException,
            CannotCreateStockInfo {
        HTTPUtils.reload();
        TradePortfolio tradePortfolioAPI = TradePortfolio.getTradePortfolio(name);
        Assert.assertEquals(tradePortfolioAPI.getAccount_name(), name);
        Portfolio portfolio = Portfolio.createPortfolioFromAPI(tradePortfolioAPI);

        Assert.assertEquals(portfolio.getName(), "API_" + name);
        Assert.assertEquals(portfolio.getCashTarget(), cashTarget);
        Assert.assertEquals(portfolio.getCashReserveTarget(), cashReserveTarget);
        Assert.assertEquals(portfolio.getMinimumOrder(), minimumOrder);
        Assert.assertEquals(portfolio.getMaxSingleOrder(), maxSingleOrder);
        Assert.assertEquals(portfolio.getRunState().getRebalancePeriod(), rebalancePeriod);
        Assert.assertEquals(portfolio.getStocks().size(), stockCount);
        Assert.assertEquals(portfolio.getMode(), mode);
        Assert.assertEquals(portfolio.shouldUseMaxCashLastYear(), portfolio.getMode().equals("MAX"));
        Assert.assertEquals(portfolio.getSource(), source);

        if (stocks != null) {
            for (Object[] stock : stocks) {
                StockInfo si = portfolio.getStockInfoBySymbol(String.valueOf(stock[0]));
                Assert.assertNotNull(si);
                Assert.assertEquals(si.getSymbol(), stock[0]);
                Assert.assertEquals(si.getType(), Types.SecType.valueOf(String.valueOf(stock[1])));
                Assert.assertEquals(si.getTargetShare(), stock[2]);
                Assert.assertEquals(si.getDeviationTrigger(), stock[3]);
            }
        }
        HTTPUtils.reload();
    }

    @Test
    public void testAllApi()
            throws IOException, URISyntaxException, APIException {
        HTTPUtils.reload();
        TradePortfolio tps[] = TradePortfolio.getAllTradePortfolios();
        Assert.assertTrue(tps.length > 1);
        for (TradePortfolio tp : tps) {
            System.out.println("tp = " + PortfolioUtils.jsonString(tp));
            Assert.assertTrue(tp.account_name.length() > 2);
            Assert.assertTrue(tp.portfolio_id > 0);
            Assert.assertNotNull(tp.items);
            Assert.assertTrue(LocalDate.parse(tp.start_dt).isBefore(LocalDate.now()));
            Assert.assertTrue(LocalDate.parse(tp.end_dt).isAfter(LocalDate.now()));
        }

    }
}
