package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.StockInfo;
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
                {"portfolio1.json", new Object[][]{
                        {"SPXL", 0.40, 0.10},
                        {"IAU",  0.10, 0.05},
                }, 0.50, 0.02, 30},
                {"portfolio2.json", new Object[][]{
                        {"SPXL",  0.40, 0.10},
                        {"FTBFX", 0.25, 0.05},
                }, 0.35, 0.10, 91},
        };
    }

    @Test(dataProvider = "portfolios")
    public void testPortfolio(String fileName, Object[][] stocks, double cashTarget, double cashReserveTarget, int rebalancePeriod) throws CannotCreateStockInfo {
        Portfolio p = null;
        try {
            p = Portfolio.createPortfolio(fileName);
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println(p.jsonStocks());
        System.out.println(p.jsonContracts());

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
    }

    @Test(expectedExceptions = Exception.class)
    public void testReserve() throws Exception {
        Portfolio p = Portfolio.createPortfolio("portfolio1.json");
        p.setCashReserveTarget(p.getCashTarget() + 0.01);
    }

    @Test(expectedExceptions = Exception.class)
    public void testTotals() throws Exception {
        Portfolio p = Portfolio.createPortfolio("portfolio1.json");
        p.setCashTarget(p.getCashTarget() + 0.01);
        p.afterLoad();
    }

    public void testSave() throws Exception {
        String filename = "testSave.json";
        PortfolioUtils.writeToOut(filename, "{\"cashTarget\":0.6}", true);
        Portfolio portfolio = PortfolioUtils.loadJsonFromOut(filename, Portfolio.class);
        Assert.assertEquals(portfolio.getCashTarget(), 0.6);
    }

    public void testGrowthPortfolio() throws Exception {
        SimpleWrapper.mainWrapper().connect();
        PortfolioManager portfolioManager = new PortfolioManager("portfolios/portfolio_growth_simple.json");
        portfolioManager.getHistoryManager().findEarliestTrade();
        portfolioManager.getPortfolio().getStocks().forEach(stockInfo -> {
            Assert.assertNotNull(stockInfo.getHeadTimestamp(), "no head timestamp for " + stockInfo.getSymbol());
        });

    }

    public void testStateFiles() throws Exception {
        PortfolioManager portfolioManager1 = new PortfolioManager("portfolios/portfolio_growth_simple.json");
        String fileName = "testStateFiles.state";
        RunState runState = portfolioManager1.getPortfolio().getRunState();

        LocalDateTime nowDT = LocalDateTime.now();
        LocalDate nowD = LocalDate.now();

        runState.setRebalancePeriod(11);
        runState.setLastRebalance(nowD.minusDays(2));
        runState.setProcessingDateTime(nowDT);
        runState.calculateNextUpdate();

        portfolioManager1.exportState(fileName);

        PortfolioManager portfolioManager2 = new PortfolioManager("portfolios/portfolio_growth_simple.json");
        portfolioManager2.restoreState(fileName);
        RunState runState2 = portfolioManager2.getPortfolio().getRunState();
        runState2.calculateNextUpdate();
        Assert.assertEquals(runState2.getLastRebalance(), runState.getLastRebalance());
        Assert.assertEquals(runState2.getNextUpdate().format(PortfolioUtils.dateDashFormatter),
                runState.getNextUpdate().format(PortfolioUtils.dateDashFormatter));
        Assert.assertEquals(runState2.getProcessingDateTimeString(), runState.getProcessingDateTimeString());
        Assert.assertEquals(runState2.getRebalancePeriod(), runState.getRebalancePeriod());
    }

    public void testSomethigIsWrong() {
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
        StockInfo stockInfo = TestUtils.createStockInfo("IAU");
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

    public void testCompleteness() {
        Assert.assertFalse(true);
    }
}
