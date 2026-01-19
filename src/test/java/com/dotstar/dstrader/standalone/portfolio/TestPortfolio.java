package com.dotstar.dstrader.standalone.portfolio;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.orders.LinearRegressionStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.standalone.TestUtils;
import com.ib.client.Types;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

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
//                            {"IUSB", 0.25, 0.05},
                    }, 0.35, 0.10, 91},
        };
    }

    @Test(dataProvider = "portfolios")
    public void testPortfolio(String fileName, String accountName, Object[][] stocks, double cashTarget, double cashReserveTarget, int rebalancePeriod) throws CannotCreateStockInfo, MissingSymbolException {
        Portfolio p;
        try {
            p = Portfolio.createPortfolioFromFile(PortfolioUtils.resourcePath(fileName));
        } catch (Exception e) {
            e.printStackTrace();
            throw new CannotCreateStockInfo("Cannot create stock", e);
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
        Portfolio portfolio = Portfolio.createPortfolioFromFile(PortfolioUtils.resourcePath("portfolio1.json"));
        portfolio.getStockInfoBySymbol("SPXL").setSymbol(null);
        portfolio.afterLoad();
    }

    public void testLoad() throws URISyntaxException, MissingSymbolException, CannotCreateStockInfo, ConfigurationException, IOException {
        Portfolio portfolio = Portfolio.createPortfolioFromFile(PortfolioUtils.resourcePath("portfolio1.json"));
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
        Portfolio p = Portfolio.createPortfolioFromFile(PortfolioUtils.resourcePath("portfolio1.json"));
        p.setCashReserveTarget(p.getCashTarget() + 0.01);
    }

    @Test(expectedExceptions = ConfigurationException.class)
    public void testTotalTarget() throws Exception {
        Portfolio p = Portfolio.createPortfolioFromFile(PortfolioUtils.resourcePath("portfolio1.json"));
        p.setCashTarget(1);
        p.afterLoad();
    }

    @Test(expectedExceptions = ConfigurationException.class)
    public void testTotals() throws Exception {
        Portfolio p = Portfolio.createPortfolioFromFile(PortfolioUtils.resourcePath("portfolio1.json"));
        p.setCashTarget(p.getCashTarget() + 0.01);
        p.afterLoad();
    }

    public void testSave() throws Exception {
        String filename = "testSave.json";
        PortfolioUtils.writeToOut(filename, "{\"cashTarget\":0.6}", true);
        Portfolio portfolio = PortfolioUtils.loadJsonFromOut(filename, Portfolio.class);
        Assert.assertEquals(portfolio.getCashTarget(), 0.6);
    }

    public void testStateFiles() throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager1 = ibWrapper.getPortfolioManager();
        portfolioManager1.setPortfolioFile("portfolios/portfolio_growth_simple.json");
        String fileName = "testStateFiles.state";
        RunState runState = portfolioManager1.getPortfolio().getRunState();

        LocalDateTime nowDT = LocalDateTime.now();
        LocalDate nowD = LocalDate.now();

        runState.setRebalancePeriod(11);
        runState.setLastRebalance(nowD.minusDays(2));
        runState.setProcessingDateTime(nowDT);
        runState.calculateNextUpdate();

        portfolioManager1.exportState(fileName);

        PortfolioManager portfolioManager2 = new PortfolioManager(ibWrapper);
        portfolioManager2.setPortfolioFile("portfolios/portfolio_growth_simple.json");
        portfolioManager2.restoreState(fileName);
        RunState runState2 = portfolioManager2.getPortfolio().getRunState();
        runState2.calculateNextUpdate();
        Assert.assertEquals(runState2.getLastRebalance(), runState.getLastRebalance());
        Assert.assertEquals(runState2.getNextUpdate().format(PortfolioUtils.dateDashFormatter),
                runState.getNextUpdate().format(PortfolioUtils.dateDashFormatter));
        Assert.assertEquals(runState2.getProcessingDateTimeString(), runState.getProcessingDateTimeString());
        Assert.assertEquals(runState2.getRebalancePeriod(), runState.getRebalancePeriod());
    }

    public void testSomethigIsWrong() throws CannotCreateStockInfo, NoPortfolioException, MissingSymbolException, ConfigurationException {
        boolean ret;
        PortfolioManager portfolioManager = new PortfolioManager(new IBWrapper());
        Portfolio p = portfolioManager.getPortfolio();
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
        String reasons = p.getReasons();
        Assert.assertTrue(reasons.contains("Was too distant"));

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
        StockInfo stockInfo = TestUtils.createStockInfo(portfolioManager, "IAU", "STK");
        stockInfo.setPosition(10);
        stockInfo.setPrice(10);
        stockInfo.setTargetShare(0.1);
        p.addStock(stockInfo);
        ret = p.validateRebalance();
        Assert.assertTrue(ret);

        p.setCashValue(960);
        stockInfo.setPosition(10);
        stockInfo.setPrice(4);
        ret = p.validateRebalance();
        Assert.assertFalse(ret);

        p.reset();
        Assert.assertEquals(p.getStocks().size(), 0);
        Assert.assertEquals(p.getTotalMarketValue(), 0.0);
        Assert.assertEquals(p.getCashValue(), 0);
        Assert.assertEquals(p.getGrossPositionValue(), 0);
        Assert.assertEquals(p.getNetLiquidation(), 0);
        Assert.assertEquals(p.getDaysSinceRebalance(), 0);
        Assert.assertFalse(p.isWasRebalancedRecently());
        Assert.assertFalse(p.isWasTooDistant());
        Assert.assertFalse(p.neededUpdate());
        Assert.assertEquals(p.getLookbackDays(), 0);
        Assert.assertEquals(p.getCashCurrentShare(), 0);
        String reasons1 = p.getReasons();
        System.out.println("reasons1 = " + reasons1);
        Assert.assertEquals(reasons1, "Days since rebalance: 0\n\n");

        Assert.assertEquals(p.getCashReserveTarget(), 0);
        Assert.assertEquals(p.getCashTarget(), 0);
        Assert.assertEquals(p.getMaxSingleOrder(), 0);
        Assert.assertEquals(p.getMinimumOrder(), 0);
        Assert.assertNull(p.getStrategyName());
        Assert.assertEquals(p.getMaxCashLastYear(), 0);
        Assert.assertEquals(p.getMode(), "STD");
        Assert.assertEquals(p.getTag(), "");

        Assert.assertEquals(runState.getRebalancePeriod(), 60);
        LocalDate orig = LocalDate.of(2000, 1, 1);
        Assert.assertEquals(runState.getLastRebalanceAsDate(), orig);
        Assert.assertEquals(runState.getLastRebalance(), "2000-01-01");
        Assert.assertNull(runState.getProcessingDateTime());
        Assert.assertNull(runState.getNextUpdate());
        Assert.assertNull(runState.getProcessingDateTimeString());
    }

    @DataProvider(name="badCompleteness")
    public Object[][] badCompleteness() {
        return new Object[][]{
                // cash, stock, gross, net, msg
                {100.0, 10.0, 12.0, 110.0,  "gross"}, // gross to big
                {100.0, 10.0,  8.0, 110.0 , "gross"}, // gross to low
                {100.0, 10.0, 10.0, 120.0 , "liquidation"}, // net to big
                {100.0, 10.0, 10.0, 100.0 , "liquidation"}, // net to low
                {101.11, 10.0, 10.0, 110.0, "liquidation"},
                {100.0, 10.11, 10.0, 110.0, "gross"},
                {100.0, 10.0, 10.11, 110.0, "gross"},
                {100.0, 10.0, 10.0, 111.12, "liquidation"},
                {100.0, -10.0, 10.0, 110.0, "liquidation"}, // neg value vs gross/liq
                {100.0, -10.0, -10.0, 90.0, "gross"}, // neg value vs gross/liq
        };
    }

    @Test(dataProvider = "badCompleteness", expectedExceptions = IncompleteAccountException.class)
    public void testCompletenessFailure(double cash, double stockValue, double gross, double net, String msg) throws Exception {
        try {
            createTestCompleteness(cash, stockValue, gross, net);
        } catch (Exception e) {
            System.out.println("e.getMessage() = " + e.getMessage());
            Assert.assertTrue(e.getMessage().contains(msg));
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
                {100.0, -10.0, 10.0, 90.0}, // test neg value vs gross
        };
    }

    @Test(dataProvider = "goodCompleteness")
    public void testCompletenessOk(double cash, double stockValue, double gross, double net) throws Exception {
        createTestCompleteness(cash, stockValue, gross, net);
    }

    private void createTestCompleteness(double cash, double stockValue, double gross, double net) throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager(new IBWrapper());
        Portfolio p = portfolioManager.getPortfolio();
        p.setCashValue(cash);
        StockInfo si = TestUtils.createStockInfo(portfolioManager, "IAU", "STK");
        si.setPosition(1);
        si.setPrice(stockValue);
        p.addStock(si);
        p.setGrossPositionValue(gross);
        p.setNetLiquidation(net);
        p.validateCompleteness();
    }

    @DataProvider(name="assetsReport")
    public Object[][] assetsReport() {
        return new Object[][]{
                {"2021-01-01T07:35:32", "position", new Object[][]{
                        // symbol, type, price, shares
                        {"CASH", "CSH", 1.0, 0.0},
                        {"SPXL2", "STK", 111.11, 10.0},
                        {"BTC2", "CRYPTO", 50000.01, 0.123456789}, // Will round up
                        {"ETH3", "CRYPTO", 50000.01, 0.123456784}, // Will round down
                }},
                {"2022-01-17T07:35:32", "position", new Object[][]{
                        // ticker, type, price, shares
                        {"CASH", "CSH", 1.0, 222.22},
                        {"SPXL2", "STK", 111.11, 10.0},
                        {"FIPDX2", "FUND", 133.01, 12345678.1234}, // Big number is fine
                        {"BTC2", "CRYPTO", 600000.01, 0.0}, // Will not have position!
                        {"ETH3", "CRYPTO", 0.0, 12345678.1234}, // Will not have position!
                }},
                {"2021-01-01T07:35:32", "price", new Object[][]{
                        // symbol, type, price, shares
                        {"CASH", "CSH", 1.0, 0.0},
                        {"SPXL2", "STK", 111.11, 10.0},
                        {"BTC2", "CRYPTO", 50000.01, 0.123456789}, // Will round up
                        {"ETH3", "CRYPTO", 50000.01, 0.123456784}, // Will round down
                }},
                {"2022-01-17T07:35:32", "price", new Object[][]{
                        // ticker, type, price, shares
                        {"CASH", "CSH", 1.0, 222.22},
                        {"SPXL2", "STK", 111.11, 10.0},
                        {"FIPDX2", "FUND", 133.01, 12345678.1234}, // Big number is fine
                        {"BTC2", "CRYPTO", 600000.01, 0.0}, // Will not have position!
                        {"ETH3", "CRYPTO", 0.0, 12345678.1234}, // Will not have position!
                }},
        };
    }

    @Test(dataProvider = "assetsReport")
    public void testAssetReport(String asOf, String mode, Object[][] stocks) throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager(new IBWrapper());
        Portfolio p = portfolioManager.getPortfolio();

        LocalDateTime date = LocalDateTime.parse(asOf);
        portfolioManager.getPortfolio().getRunState().setProcessingDateTime(date);

        for (Object[] stock : stocks) {
            String symbol = (String) stock[0];
            String type = (String) stock[1];
            double price = (double) stock[2];
            double position = (double) stock[3];
            if (symbol.equals("CASH")) {
                p.setCashValue(position);
            } else {
                StockInfo si = TestUtils.createStockInfo(portfolioManager, symbol, type);
                si.setPrice(price);
                si.setPosition(position);
            }
        }
        Map<String, Object> report = p.getAssetReport("myCode", mode);
        System.out.println("report = " + PortfolioUtils.jsonPrettyString(report));

        Assert.assertEquals(report.get("timestamp"), PortfolioUtils.dateTimeIsoFormatter.format(date));
        ArrayList<HashMap<String, Object>> stockData = (ArrayList<HashMap<String, Object>>) report.get("symbols");
//        Assert.assertEquals(stockData.size(), p.getStocks().size()+1); TODO: READD
        if (mode.equals("position")) {
            HashMap<String, Object> cash = stockData.stream()
                    .filter(map -> map.get("name").equals("CASH")).findFirst().get();
            Assert.assertEquals(cash.get("position"), p.getCashValue());
            Assert.assertEquals(cash.get("type"), "CSH");
            Assert.assertNull(cash.get("price"));
        }

        p.getStocks().forEach(stockInfo -> {
            System.out.println("stockInfo = " + stockInfo.getSymbol());
            double price = 0, position = 0;
            String type = "";
            for (Object[] stock : stocks) {
                String symbol = (String) stock[0];
                if (symbol.equals(stockInfo.getSymbol())) {
                    type = (String) stock[1];
                    price = (double) stock[2];
                    position = (double) stock[3];
                    break;
                }
            }

            Optional<HashMap<String, Object>> dataOpt = stockData.stream().filter(map -> map.get("name").equals(stockInfo.getSymbol())).findFirst();
            if (mode.equals("position") && position == 0.0) {
                Assert.assertTrue(dataOpt.isEmpty());
            } else {
                HashMap<String, Object> data = dataOpt.get();
                Assert.assertNotNull(data);
                Assert.assertEquals(data.get("type"), type);

                if (mode.equals("price")) {
                    Assert.assertNull(data.get("position"));
                    Assert.assertEquals(data.get("price"), String.format("%.2f", price));
                } else {
                    Assert.assertNull(data.get("price"));
                    Assert.assertEquals(data.get("position"), String.format("%.8f", position));
                }
            }
        });
    }

    // TODO Test things that should change total market value of portfolio

    public void testLevels() throws IOException, URISyntaxException {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager1 = ibWrapper.getPortfolioManager();
        LinearRegressionStrategy lr = new LinearRegressionStrategy(portfolioManager1, 0);
        lr.addLevel("SOXL", 0.5, 0.5, 0.5, "SPXL");
        lr.addLevel("SOXL", 0.1, 0.1, 0.1, "SPXL");
        Portfolio port = new Portfolio();
        port.setLevels(lr.getLevels());
        String p1 = PortfolioUtils.jsonString(port);
        String filename = "test/DSTrader/testSaveLR.json";
        Portfolio p2 = PortfolioUtils.loadJsonFromOut(filename, Portfolio.class);
        Assert.assertEquals(p1, PortfolioUtils.jsonString(p2));
    }

    public void testGetDistanceBreakdown() throws CannotCreateStockInfo, NoPortfolioException, MissingSymbolException, ConfigurationException {
        PortfolioManager portfolioManager = new PortfolioManager(new IBWrapper());
        Portfolio p = portfolioManager.getPortfolio();

        // Setup: 90% cash (target 80%), 10% stock (target 20%)
        p.setCashValue(900);
        p.setCashTarget(0.8);

        StockInfo stockInfo = TestUtils.createStockInfo(portfolioManager, "SPXL", "STK");
        stockInfo.setPosition(10);
        stockInfo.setPrice(10); // value = 100
        stockInfo.setTargetShare(0.2);
        p.addStock(stockInfo);
        p.updateTotalMarketValue(); // total = 1000

        String breakdown = p.getDistanceBreakdown();
        System.out.println("breakdown = " + breakdown);

        // Verify breakdown contains expected info
        Assert.assertTrue(breakdown.contains("CASH:"), "Should contain CASH");
        Assert.assertTrue(breakdown.contains("90.0%"), "Cash current share should be 90%");
        Assert.assertTrue(breakdown.contains("target 80.0%"), "Cash target should be 80%");
        Assert.assertTrue(breakdown.contains("+10.0%"), "Cash diff should be +10%");
        Assert.assertTrue(breakdown.contains("SPXL:"), "Should contain SPXL");
        Assert.assertTrue(breakdown.contains("10.0%"), "SPXL current share should be 10%");
        Assert.assertTrue(breakdown.contains("target 20.0%"), "SPXL target should be 20%");
        Assert.assertTrue(breakdown.contains("-10.0%"), "SPXL diff should be -10%");
    }

    public void testGetDistanceBreakdown_SmallDiffsNotShown() throws CannotCreateStockInfo, NoPortfolioException, MissingSymbolException, ConfigurationException {
        PortfolioManager portfolioManager = new PortfolioManager(new IBWrapper());
        Portfolio p = portfolioManager.getPortfolio();

        // Setup: cash and stock very close to target (< 1% off)
        p.setCashValue(805);
        p.setCashTarget(0.8);

        StockInfo stockInfo = TestUtils.createStockInfo(portfolioManager, "SPXL", "STK");
        stockInfo.setPosition(10);
        stockInfo.setPrice(19.5); // value = 195, total = 1000
        stockInfo.setTargetShare(0.2);
        p.addStock(stockInfo);
        p.updateTotalMarketValue();

        String breakdown = p.getDistanceBreakdown();
        System.out.println("breakdown (small diff) = " + breakdown);

        // SPXL should not appear since diff is < 1%
        Assert.assertTrue(breakdown.contains("CASH:"), "Should contain CASH");
        Assert.assertFalse(breakdown.contains("SPXL:"), "SPXL should not appear (diff < 1%)");
    }
}
