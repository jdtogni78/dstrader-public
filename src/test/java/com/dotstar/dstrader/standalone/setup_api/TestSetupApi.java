package com.dotstar.dstrader.standalone.setup_api;

import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolioResponse;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
import com.ib.client.Types;
import org.apache.http.entity.BasicHttpEntity;
import org.apache.http.util.EntityUtils;
import org.mockito.Mockito;
import org.mockito.internal.matchers.Null;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.*;
import java.net.URISyntaxException;
import java.util.ArrayList;

import org.mockito.*;

import static org.mockito.ArgumentMatchers.any;

@Test
public class TestSetupApi {
    @DataProvider(name="portfolios")
    public Object[][] dpPortfolios() {
        return new Object[][]{
                {"portfolio_api_response1.json", "acct1",
                        0.15, 0.05, 0.20, 100.00, 90,
                        new Object[][]{
                                {"SPXL", "STK", 0.15, 0.07},
                                {"SOXL", "STK", 0.12, 0.08},
                        }},
                {"portfolio_api_response.json", "acct1",
                        0.15, 0.05, 0.20, 100.00, 90,
                        new Object[][]{
                                {"SPXL", "STK", 0.15, 0.07},
                                {"SOXL", "STK", 0.12, 0.07},
                                {"TECL", "STK", 0.12, 0.07000},
                                {"IAU", "STK", 0.15, 0.04000},
                                {"IUSB", "STK", 0.10, 0.02000},
                                {"GTIP", "STK", 0.10, 0.02000},
                                {"ETH", "CRYPTO", 0.05, 0.02500},
                                {"BTC", "CRYPTO", 0.03, 0.01500},
                                {"LTC", "CRYPTO", 0.02, 0.01000},
                        }},
        };
    }

    @Test(dataProvider = "portfolios")
    public void testGoodResponse(
            String fileName, String accountName,
            double cashTarget,
            double cashReserveTarget,
            double maxSingleOffer,
            double minimumOrder,
            int rebalancePeriod,
            Object[][] stocks) throws IOException, URISyntaxException {
        String content = PortfolioUtils.loadFromFile(PortfolioUtils.resourcePath(fileName));
        TradePortfolioResponse r = PortfolioUtils.loadJsonString(content, TradePortfolioResponse.class);
        Assert.assertTrue(r.success);

        TradePortfolio p = r.data;
//        TradePortfolio p = r.data.get(0);
        Assert.assertEquals(p.account_name, accountName);
        Assert.assertEquals(p.cash_reserve_target, cashReserveTarget);
        Assert.assertEquals(p.cash_target, cashTarget);
        Assert.assertEquals(p.rebalance_period, rebalancePeriod);
        Assert.assertEquals(p.max_single_order, maxSingleOffer);
        Assert.assertEquals(p.minimum_order, minimumOrder);

        for (Object[] stock : stocks) {
            String symbol = (String) stock[0];
            System.out.println("stock = " + PortfolioUtils.jsonString(stock));
            String type = (String) stock[1];
            double target = (double) stock[2];
            double deviation = (double) stock[3];

            boolean found = false;
            for (TradePortfolio.Item item: p.items) {
                if (item.symbol.equals(symbol)) {
                    found = true;
                    Assert.assertEquals(item.target_share, target);
                    Assert.assertEquals(item.deviation_trigger, deviation);
                    Assert.assertEquals(item.type, type);
                }
            }
            Assert.assertTrue(found, "Cant find "+symbol);
        }
    }

    @DataProvider(name="missing")
    public Object[][] dpMissing() {
        return new Object[][]{
                {   null, 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1",  0.0, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15,  0.0, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05,  0.0,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,    0.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00,  0, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {null,   "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL",  null,   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",    0.0, 0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15,  0.0}, {"SOXL", "STK", 0.70, 0.08}}},

                {"acct1", 0.16, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.16, 0.20,  100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 1.01,  100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20, -100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00,  1, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00,366, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"XXXXXX", "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
//                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "AAAAA", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.16, -0.01}, {"SOXL", "STK", 0.70, 0.08}}},
        };
    }

    @Test(dataProvider = "missing", expectedExceptions = {ConfigurationException.class, MissingSymbolException.class})
    public void testMissingFields(
            String accountName,
            Double cashTarget,
            Double cashReserveTarget,
            Double maxSingleOrder,
            Double minimumOrder,
            Integer rebalancePeriod,
            Object[][] stocks) throws IOException, URISyntaxException, MissingSymbolException, ConfigurationException, CannotCreateStockInfo {

        String fileName = "portfolio_api_response1.json";
        String content = PortfolioUtils.loadFromFile(PortfolioUtils.resourcePath(fileName));
        TradePortfolioResponse r = PortfolioUtils.loadJsonString(content, TradePortfolioResponse.class);

        TradePortfolio p = r.data;
        p.account_name        = accountName;
        p.cash_reserve_target = cashReserveTarget;
        p.cash_target         = cashTarget;
        p.rebalance_period    = rebalancePeriod;
        p.max_single_order    = maxSingleOrder;
        p.minimum_order       = minimumOrder;

        p.items.get(0).symbol = (String) stocks[0][0];
        for (Object[] stock : stocks) {
            System.out.println("stock = " + PortfolioUtils.jsonString(stock));
            String symbol = (String) stock[0];
            String type = (String) stock[1];
            Double target = (Double) stock[2];
            Double deviation = (Double) stock[3];

            for (TradePortfolio.Item item : p.items) {
                if (item.symbol != null && item.symbol.equals(symbol)) {
                    item.target_share      = target;
                    item.deviation_trigger  = deviation;
                    item.type              = type;
                }
            }
        }

        Portfolio portfolio = Portfolio.createPortfolioFromAPI(r.data);
    }

    // TODO: Test bad values per field
    // TODO: Test bad symbol

    @DataProvider(name="badPortfolios")
    public Object[][] dpBadPortfolios() {
        return new Object[][]{
                {"portfolio_api_response_err.json", "One Error"},
                // TODO: create missing fields on either portfolio or stocks
        };
    }

    @Test(dataProvider = "badPortfolios") //, expectedExceptions = APIException.class
    public void testBadResponse(String fileName, String message) throws URISyntaxException, IOException {
        String content = PortfolioUtils.loadFromFile(PortfolioUtils.resourcePath(fileName));
        TradePortfolioResponse r = PortfolioUtils.loadJsonString(content, TradePortfolioResponse.class);
        Assert.assertFalse(r.success);
        Assert.assertNull(r.data);
        Assert.assertEquals(r.message, message);
    }

    @Test
    public void testApi() throws IOException, URISyntaxException, APIException, MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        TradePortfolio tradePortfolioAPI = TradePortfolio.createAPIPortfolio();
        String name = "U0000005";
        Assert.assertEquals(tradePortfolioAPI.getAccount_name(), name);
        Portfolio portfolio = Portfolio.createPortfolioFromAPI(tradePortfolioAPI);

        Assert.assertEquals(portfolio.getName(), name);
        Assert.assertEquals(portfolio.getCashTarget(), 0.15);
        Assert.assertEquals(portfolio.getCashReserveTarget(), 0.05);
        Assert.assertEquals(portfolio.getMinimumOrder(), 100.0);
        Assert.assertEquals(portfolio.getMaxSingleOrder(), 0.20);
        Assert.assertEquals(portfolio.getRunState().getRebalancePeriod(), 90);
        Assert.assertEquals(portfolio.getStocks().size(), 9);

        StockInfo si = portfolio.getStockInfoBySymbol("SOXL");
        Assert.assertNotNull(si);
        Assert.assertEquals(si.getTargetShare(), 0.12);
        Assert.assertEquals(si.getDeviationTrigger(), 0.07);
        Assert.assertEquals(si.getType(), Types.SecType.STK);

        si = portfolio.getStockInfoBySymbol("ETH");
        Assert.assertNotNull(si);
        Assert.assertEquals(si.getType(), Types.SecType.CRYPTO);
        Assert.assertEquals(si.getTargetShare(), 0.05);
        Assert.assertEquals(si.getDeviationTrigger(), 0.025);

    }
}
