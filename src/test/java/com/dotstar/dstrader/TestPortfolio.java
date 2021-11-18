package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.ib.client.Types;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Test
public class TestPortfolio {
    @DataProvider(name="portfolios")
    public Object[][] dpPortfolios() {
        return new Object[][]{
                //  {symb, tgt%, devi},  total, totcost
                {"portfolio1.json", "test1a",
                    new Object[][]{
                        {"SPXL", 0.40, 0.10},
                        {"IAU",  0.10, 0.05},
                    }, 0.50, 0.02, 30},
                {"portfolio2.json", "test2",
                    new Object[][]{
                        {"SPXL",  0.40, 0.10},
                        {"FTBFX", 0.25, 0.05},
                    }, 0.35, 0.10, 91},
        };
    }

    @Test(dataProvider = "portfolios")
    public void testPortfolio(String fileName, String accountName, Object[][] stocks, double cashTarget, double cashReserveTarget, int rebalancePeriod) throws CannotCreateStockInfo {
        Portfolio p = null;
        try {
            p = Portfolio.createPortfolio(PortfolioUtils.resourcePath(fileName));
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println(p.jsonStocks());
        System.out.println(p.jsonContracts());

        Assert.assertEquals(p.getAccountName(), accountName);
        Assert.assertEquals(p.getCashReserveTarget(), cashReserveTarget);
        Assert.assertEquals(p.getCashTarget(), cashTarget);
        Assert.assertEquals(p.getRunState().getRebalancePeriod(), rebalancePeriod);

        for (Object[] stock : stocks) {
            String symbol = (String) stock[0];
            double target = (double) stock[1];
            double deviation = (double) stock[2];

            boolean found = false;
            for (StockInfo stockInfo : p.getStocks()) {
                if (stockInfo.getSymbol().equals(symbol)) {
                    found = true;
                    Assert.assertEquals(stockInfo.getTargetShare(), target);
                    Assert.assertEquals(stockInfo.getDeviationTrigger(), deviation);
                    Assert.assertEquals(stockInfo.getContract().symbol(), symbol);
                }
            }
            Assert.assertTrue(found, "Cant find "+symbol);
        }
        StockInfo si = p.getStockInfoBySymbol("SPXL");
        Assert.assertNotNull(si);
        Assert.assertNotNull(p.getStockInfoById(si.getId()));
        p.delete(p.getStockInfoBySymbol("SPXL"));
        Assert.assertNull(p.getStockInfoBySymbol("SPXL"));
        Assert.assertNull(p.getStockInfoById(si.getId()));
    }

    @Test(expectedExceptions = MissingSymbolException.class)
    public void testNoSymbol() throws URISyntaxException, MissingSymbolException, CannotCreateStockInfo, ConfigurationException, IOException {
        Portfolio portfolio = Portfolio.createPortfolio(PortfolioUtils.resourcePath("portfolio1.json"));
        portfolio.getStockInfoBySymbol("SPXL").setSymbol(null);
        portfolio.afterLoad();
    }

    public void testLoad() throws URISyntaxException, MissingSymbolException, CannotCreateStockInfo, ConfigurationException, IOException {
        Portfolio portfolio = Portfolio.createPortfolio(PortfolioUtils.resourcePath("portfolio1.json"));
        Assert.assertEquals(portfolio.getCashTarget(), 0.5);
        Assert.assertEquals(portfolio.getCashReserveTarget(), 0.02);

        Assert.assertEquals(portfolio.getRunState().getRebalancePeriod(), 30);

        StockInfo stockInfo = portfolio.getStockInfoBySymbol("SPXL");
        Assert.assertEquals(stockInfo.getSymbol(), "SPXL");
        Assert.assertEquals(stockInfo.getType(), Types.SecType.STK);
        Assert.assertEquals(stockInfo.getTargetShare(), 0.4);
        Assert.assertEquals(stockInfo.getDeviationTrigger(), 0.1);
    }

    @Test(expectedExceptions = ConfigurationException.class)
    public void testReserve() throws Exception {
        Portfolio p = Portfolio.createPortfolio(PortfolioUtils.resourcePath("portfolio1.json"));
        p.setCashReserveTarget(p.getCashTarget() + 0.01);
    }

    @Test(expectedExceptions = ConfigurationException.class)
    public void testTotalTarget() throws Exception {
        Portfolio p = Portfolio.createPortfolio(PortfolioUtils.resourcePath("portfolio1.json"));
        p.setCashTarget(1);
        p.afterLoad();
    }

    @Test(expectedExceptions = ConfigurationException.class)
    public void testTotals() throws Exception {
        Portfolio p = Portfolio.createPortfolio(PortfolioUtils.resourcePath("portfolio1.json"));
        p.setCashTarget(p.getCashTarget() + 0.01);
        p.afterLoad();
    }

    public void testSave() throws Exception {
        String filename = "testSave.json";
        PortfolioUtils.writeToOut(filename, "{\"cashTarget\":0.6}", true);
        Portfolio portfolio = PortfolioUtils.loadJsonFromOut(filename, Portfolio.class);
        Assert.assertEquals(portfolio.getCashTarget(), 0.6);
    }

    //TODO restore this
//    public void testGrowthPortfolio() throws Exception {
//        PortfolioManager portfolioManager = new PortfolioManager("portfolios/portfolio_growth_simple.json");
//        IBWrapper.reconnect();
//        portfolioManager.getHistoryManager().findEarliestTrade();
//        portfolioManager.getPortfolio().getStocks().forEach(stockInfo -> {
//            Assert.assertNotNull(stockInfo.getHeadTimestamp(), "no head timestamp for " + stockInfo.getSymbol());
//        });
//
//    }

    public void testStateFiles() throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager1 = new PortfolioManager(ibWrapper, "portfolios/portfolio_growth_simple.json");
        String fileName = "testStateFiles.state";
        RunState runState = portfolioManager1.getPortfolio().getRunState();

        LocalDateTime nowDT = LocalDateTime.now();
        LocalDate nowD = LocalDate.now();

        runState.setRebalancePeriod(11);
        runState.setLastRebalance(nowD.minusDays(2));
        runState.setProcessingDateTime(nowDT);
        runState.calculateNextUpdate();

        portfolioManager1.exportState(fileName);

        PortfolioManager portfolioManager2 = new PortfolioManager(ibWrapper, "portfolios/portfolio_growth_simple.json");
        portfolioManager2.restoreState(fileName);
        RunState runState2 = portfolioManager2.getPortfolio().getRunState();
        runState2.calculateNextUpdate();
        Assert.assertEquals(runState2.getLastRebalance(), runState.getLastRebalance());
        Assert.assertEquals(runState2.getNextUpdate().format(PortfolioUtils.dateDashFormatter),
                runState.getNextUpdate().format(PortfolioUtils.dateDashFormatter));
        Assert.assertEquals(runState2.getProcessingDateTimeString(), runState.getProcessingDateTimeString());
        Assert.assertEquals(runState2.getRebalancePeriod(), runState.getRebalancePeriod());
    }

    public void testSomethigIsWrong() throws CannotCreateStockInfo, NoPortfolioException {
        boolean ret;

        Portfolio p = new Portfolio();
        RunState runState = p.getRunState();

        LocalDateTime nowDT = LocalDateTime.now();
        LocalDate nowD = LocalDate.now();

        int days=10;
        runState.setRebalancePeriod(1); // doesnt matter
        runState.setLastRebalance(nowD.minusDays(days));
        runState.setProcessingDateTime(nowDT);
        p.setAlertTargetDeviation(0.1);
        p.setCashValue(1000);

        p.setCashTarget(0.1);
        ret = p.validateRebalance();
        Assert.assertFalse(ret);

        p.setCashTarget(1);
        ret = p.validateRebalance();
        Assert.assertTrue(ret);

        p.setCashTarget(0.9);
        ret = p.validateRebalance();
        Assert.assertTrue(ret);

        runState.setLastRebalance(nowD.minusDays(days+1));
        p.setCashTarget(0.1);
        ret = p.validateRebalance();
        Assert.assertTrue(ret);

        runState.setLastRebalance(nowD.minusDays(days));
        p.setCashTarget(0.89);
        ret = p.validateRebalance();
        Assert.assertFalse(ret);

        // lets reset
        p.setCashTarget(0.9);
        p.setCashValue(900);
        StockInfo stockInfo = TestUtils.createStockInfo("IAU", "STK");
        stockInfo.setPosition(10);
        stockInfo.setPrice(10);
        stockInfo.setTargetShare(0.1);
        p.add(stockInfo);
        ret = p.validateRebalance();
        Assert.assertTrue(ret);

        p.setCashValue(960);
        stockInfo.setPosition(10);
        stockInfo.setPrice(4);
        ret = p.validateRebalance();
        Assert.assertFalse(ret);
    }

    @DataProvider(name="badCompleteness")
    public Object[][] badCompleteness() {
        return new Object[][]{
                // cash, stock, gross, net, msg
                {100.0, 10.0, 12.0, 110.0, "Calculated"}, // gross to big
                {100.0, 10.0,  8.0, 110.0 , "Calculated"}, // gross to low
                {100.0, 10.0, 10.0, 120.0 , "Aggregate"}, // net to big
                {100.0, 10.0, 10.0, 100.0 , "Aggregate"}, // net to low
                {101.11, 10.0, 10.0, 110.0, "Aggregate"},
                {100.0, 10.11, 10.0, 110.0, "Calculated"},
                {100.0, 10.0, 10.11, 110.0, "Calculated"},
                {100.0, 10.0, 10.0, 111.12, "Aggregate"},
        };
    }

    @Test(dataProvider = "badCompleteness", expectedExceptions = IncompleteAccountException.class)
    public void testCompletenessFailure(double cash, double stockValue, double gross, double net, String msg) throws Exception {
        try {
            createTestCompleteness(cash, stockValue, gross, net);
        } catch (Exception e) {
            Assert.assertTrue(e.getMessage().startsWith(msg));
            throw e;
        }
    }

    @DataProvider(name="goodCompleteness")
    public Object[][] goodCompleteness() {
        return new Object[][]{
                // cash, stock, gross, net
                {100.0, 10.0, 10.0, 110.0},
                {101.1, 10.0, 10.0, 110.0},
                {100.0, 10.1, 10.0, 110.0},
                {100.0, 10.0, 10.1, 110.0},
                {100.0, 10.0, 10.0, 111.11},
        };
    }

    @Test(dataProvider = "goodCompleteness")
    public void testCompletenessOk(double cash, double stockValue, double gross, double net) throws Exception {
        createTestCompleteness(cash, stockValue, gross, net);
    }

    private void createTestCompleteness(double cash, double stockValue, double gross, double net) throws Exception {
        Portfolio p = new Portfolio();
        p.setCashValue(cash);
        StockInfo si = TestUtils.createStockInfo("IAU", "STK");
        si.setPosition(1);
        si.setPrice(stockValue);
        p.add(si);
        p.setGrossPositionValue(gross);
        p.setNetLiquidation(net);
        p.validateCompleteness();
    }

    // TODO Test things that should change total market value of portfolio

}
