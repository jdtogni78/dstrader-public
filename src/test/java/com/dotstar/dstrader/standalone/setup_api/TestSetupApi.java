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
                        0.15, 0.05, 0.20, 100.00, 90, "MAX",
                        new Object[][]{
                                {"SPXL", "STK", 0.15, 0.07},
                                {"SOXL", "STK", 0.12, 0.08},
                        }},
                {"portfolio_api_response.json", "acct1",
                        0.15, 0.05, 0.20, 100.00, 90, null,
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
            String mode,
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
        Assert.assertEquals(p.mode, mode);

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
                // accountName, cashTarget, cashReserveTarget, maxSingleOrder, minimumOrder, rebalancePeriod, stocks, msg
                // stocks = {symbol, type, target, deviation}
                {   null, 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "Missing accountName for"},
                {"acct1",  0.0, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "Cash reserve (0.05) must be smaller than cash target: 0.0"},
                {"acct1", 0.15,  0.0, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "cashReserveTarget cannot be zero or negative (0.0) for API_acct1"},
                {"acct1", 0.15, 0.05,  0.0,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "maxSingleOrder cannot be zero or negative (0.0)"},
                {"acct1", 0.15, 0.05, 0.20,    0.00, 90, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "minimumOrder cannot be zero or negative (0.0)"},
                {"acct1", 0.15, 0.05, 0.20,  100.00,  0, new Object[][]{ {"SPXL", "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "rebalance period cannot be less than 1 week (0)"},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {null,   "STK",   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "Missing symbol"},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL",  null,   0.15, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "Name is null"},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",    0.0, 0.07}, {"SOXL", "STK", 0.70, 0.08}}, "deviationTrigger (0.07) cannot be more than targetShare (0.0)"},
//                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.15,  0.0}, {"SOXL", "STK", 0.70, 0.08}}, "deviationTrigger cannot be negative (0.0)"},

                {"acct1", 0.16, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}, "Target needs to add to 100%, found 101.0%"},
                {"acct1", 0.15, 0.16, 0.20,  100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}, "Cash reserve (0.16) must be smaller than cash target: 0.15"},
                {"acct1", 0.15, 0.05, 1.01,  100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}, "maxSingleOrder cannot be more than 100% (1.01)"},
                {"acct1", 0.15, 0.05, 0.20, -100.00, 90, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}, "minimumOrder cannot be zero or negative (-100.0)"},
                {"acct1", 0.15, 0.05, 0.20,  100.00,  1, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}, "rebalance period cannot be less than 1 week (1)"},
                {"acct1", 0.15, 0.05, 0.20,  100.00,366, new Object[][]{ {"SPXL",   "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}, "rebalance period cannot be more than a year (366)"},
//                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"XXXXXX", "STK", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "AAAAA", 0.15,  0.07}, {"SOXL", "STK", 0.70, 0.08}}, "No enum constant"},
                {"acct1", 0.15, 0.05, 0.20,  100.00, 90, new Object[][]{ {"SPXL", "STK",   0.16, -0.01}, {"SOXL", "STK", 0.70, 0.08}}, "deviationTrigger cannot be negative (-0.01)"},
        };
    }

    @Test(dataProvider = "missing", expectedExceptions = {ConfigurationException.class, MissingSymbolException.class})
    public void testMissingFields(
            String accountName,
            Double cashTarget, Double cashReserveTarget, Double maxSingleOrder, Double minimumOrder, Integer rebalancePeriod,
            Object[][] stocks, String msg)
            throws IOException, URISyntaxException, MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        try {
            _testMissingFields(accountName, cashTarget, cashReserveTarget, maxSingleOrder, minimumOrder, rebalancePeriod, stocks);
        } catch (Exception e) {
            e.printStackTrace();
            Assert.assertTrue(e.getMessage().contains(msg));
            throw e;
        }
    }

    private void _testMissingFields(
            String accountName,
            Double cashTarget, Double cashReserveTarget, Double maxSingleOrder, Double minimumOrder, Integer rebalancePeriod,
            Object[][] stocks)
            throws IOException, URISyntaxException, MissingSymbolException, ConfigurationException, CannotCreateStockInfo {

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

        Portfolio.createPortfolioFromAPI(r.data);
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

}
