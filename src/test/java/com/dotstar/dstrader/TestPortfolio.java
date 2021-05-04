package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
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
        Assert.assertEquals(p.getRebalancePeriod(), rebalancePeriod);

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

    @DataProvider(name="dates")
    public Object[][] dpDates() {
        return new Object[][]{
                //  {symb, tgt%, devi},  total, totcost
                {15, "2021-01-02", "2021-01-16"},
                {15, "2021-01-05", "2021-01-16"},
                {15, "2021-01-16", "2021-01-31"},
                {15, "2021-01-17", "2021-01-31"},
                {15, "2021-01-31", "2021-02-15"},
                {15, "2021-02-01", "2021-02-15"},
                {180, "2020-12-29", "2021-01-01"},
                {180, "2021-01-01", "2021-06-30"},
                {180, "2021-01-02", "2021-06-30"},
                {180, "2021-06-29", "2021-06-30"},
                {180, "2021-06-30", "2021-12-27"},
                {180, "2021-07-01", "2021-12-27"},
                {180, "2021-12-26", "2021-12-27"},
                {180, "2021-12-27", "2022-01-01"},
                {180, "2021-12-28", "2022-01-01"},
        };
    }

    @Test(dataProvider = "dates")
    public void testNextRebalance(int rebalancePeriod, String lastRebalance, String expected) {
        Portfolio p = new Portfolio();
        p.setRebalancePeriod(rebalancePeriod);

        p.setLastRebalance(LocalDate.parse(lastRebalance));
        p.calculateNextUpdate();
        Assert.assertEquals(PortfolioUtils.dateDashFormatter.format(p.getNextUpdate()), expected);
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

    public void testCycleDay() throws ConfigurationException, IOException, MissingSymbolException, URISyntaxException, CannotCreateStockInfo {
        Portfolio portfolio = Portfolio.createPortfolio(PortfolioUtils.resourcePath("portfolio1.json"));
        portfolio.cycleDay();
        LocalDate date = LocalDate.of(2000,03, 31);
        portfolio.setNextUpdate(date);
        portfolio.cycleDay();
        LocalDateTime datetime = LocalDate.of(2000,04, 2).atTime(10,0);

        // throwed exception
        portfolio.setProcessingDateTime(datetime);
        portfolio.cycleDay();
    }
}
