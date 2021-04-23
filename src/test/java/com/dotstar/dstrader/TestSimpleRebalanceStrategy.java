package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.*;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.orders.SimulatedOrderExecutor;
import com.dotstar.dstrader.portfolio.orders.StockOrder;
import com.ib.client.Order;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Test
public class TestSimpleRebalanceStrategy {
    @DataProvider(name="isDue")
    public Object[][] dpIsDue() {
        return new Object[][]{
                //days, isDue
                {    0, false},
                {    1, false},
                {   -1, true},
        };
    }

    @Test(dataProvider = "isDue")
    public void testIsDue(int days, boolean expected) {
        LocalDate today = LocalDate.parse("2021-01-01");
        LocalDate dt = today.plusDays(days);
        Portfolio p = new Portfolio();
        p.setRebalancePeriod(10);
        p.setLastRebalance(dt);
        p.setProcessingDate(today);
        p.calculateNextUpdate();
        Assert.assertEquals(p.isDueByDate(), expected);
    }

    @DataProvider(name="needsUpdate")
    public Object[][] dpNeedsUpdate() {
        return new Object[][]{
                //symb, mktval, tgt%, devi,  total, rebal, days, isDue, needs
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,    0, false, false},
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,   -1,  true, true},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,     0, false, true},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,    -1,  true, true},
        };
    }
    @Test(dataProvider = "needsUpdate")
    public void testNeedsUpdate(String symbol, double marketValue, double targetShare, double deviation,
            double totalMarketValue, boolean rebalance,
            int days, boolean isDue, boolean expected) {

        LocalDate today = LocalDate.parse("2021-01-01");
        LocalDate dt = today.plusDays(days);
        Portfolio p = new Portfolio();
        p.setCashValue(totalMarketValue-marketValue);
        StockInfo si = StockInfo.builder()
                .symbol(symbol)
                .targetShare(targetShare)
                .deviationTrigger(deviation)
                .position(1)
                .price(marketValue)
                .build();
        p.add(si);
        p.setRebalancePeriod(10);
        p.setLastRebalance(dt);
        p.setProcessingDate(today);
        p.calculateNextUpdate();
        Assert.assertEquals(si.getMarketValue(), marketValue);
        Assert.assertEquals(p.isDueByDate(), isDue);
        Assert.assertEquals(si.needsRebalance(), rebalance);
        Assert.assertEquals(p.needsUpdate(), expected);
    }


    @DataProvider(name="rebalancePlan")
    public Object[][] dpRebalancePlan() {
        return new Object[][]{
                           //  {symb, mktval, tgt%, price, action, qty},  total, totcost
                {new Object[][]{{"SOXL", 100.0, 0.10, 50.0, "NA",   0.0}}, 1000.0, 0.0},
                {new Object[][]{{"SOXL", 125.0, 0.10, 50.0, "NA",   0.0}}, 1000.0, 0.0},
                {new Object[][]{{"SOXL", 126.0, 0.10, 50.0, "SELL", 1.0}}, 1000.0, -50.0},
                {new Object[][]{
                        {"SOXL", 126.0, 0.10, 50.0, "SELL", 1.0},
                        {"SPXL",   0.0, 0.10, 50.0,  "BUY", 2.0},
                    }, 1000.0, 50.0},
        };
    }

    @Test(dataProvider = "rebalancePlan")
    public void testRebalancePlan(Object[][] stocks, double totalMarketValue, double expectedTotalCost) {
        LocalDate dt = LocalDate.now().plusDays(-1);
        PortfolioManager pm = new PortfolioManager();
        Portfolio p = pm.getPortfolio();
        p.setRebalancePeriod(10);
        p.setLastRebalance(dt);
        double allMktValue = createStocks(stocks, p);

        p.setCashValue(totalMarketValue-allMktValue);

        SimpleRebalanceStrategy am = pm.getAdjustmentManager();
        List<StockOrder> plan = am.createRebalancePlan();
        System.out.println(am.jsonPlan(plan));

        double totalCost=0;
        for (Object[] stock : stocks) {
            StockOrder so = null;
            for (StockOrder tmp : plan) {
                if (tmp.stockInfo.getSymbol().equals(stock[0])) {
                    so = tmp;
                    break;
                }
            }
            if (!stock[4].equals("NA")) {
                Assert.assertNotNull(so);
                Assert.assertEquals(stock[4], so.order.action().toString());
                Assert.assertEquals(stock[5], so.order.totalQuantity());
                totalCost += (so.order.action().toString().equals("SELL")?-1:1) *
                        so.stockInfo.getPriceOf(so.order.totalQuantity());
            }
        }
        Assert.assertEquals(totalCost, expectedTotalCost);
    }

    private double createStocks(Object[][] stocks, Portfolio p) {
        double allMktValue = 0;
        for (Object[] stock : stocks) {
            String symbol= (String) stock[0];
            double marketValue = (double) stock[1];
            double targetShare = (double) stock[2];
            double price = (double) stock[3];

            StockInfo si = StockInfo.builder()
                    .symbol(symbol)
                    .targetShare(targetShare)
                    .price(price)
                    .position(marketValue/price)
                    .build();
            p.add(si);

            allMktValue += marketValue;
        }
        return allMktValue;
    }


    @DataProvider(name="closedStatuses")
    public Object[][] dpClosedStatuses() {
        return new Object[][]{
                {"ApiCancelled"},
                {"Cancelled"},
                {"Filled"},
        };
    }

    @DataProvider(name="openStatuses")
    public Object[][] dpOpenStatuses() {
        return new Object[][]{
                {"ApiPending"},
                {"Inactive"},
                {"PendingSubmit"},
                {"PendingCancel"},
                {"PreSubmitted"},
                {"Submitted"},
        };
    }

    @Test(dataProvider = "closedStatuses")
    public void testPlanExecutionNoOpenOrders(String status) {
        PortfolioManager portfolioManager = new PortfolioManager();
        SimpleRebalanceStrategy simpleRebalanceStrategy = portfolioManager.getAdjustmentManager();
        simpleRebalanceStrategy.orderStatus(1,status, 1,1,1,1,1,1,1,
                null, 1);
        Assert.assertFalse(simpleRebalanceStrategy.hasOpenOrders());
    }

    @Test(expectedExceptions = Exception.class, dataProvider = "openStatuses")
    public void testPlanExecutionHasOpenOrders(String status) throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager();
        SimpleRebalanceStrategy simpleRebalanceStrategy = portfolioManager.getAdjustmentManager();
        simpleRebalanceStrategy.orderStatus(1,status, 1,1,1,1,1,1,1,
                null, 1);
        Assert.assertTrue(simpleRebalanceStrategy.hasOpenOrders());
        simpleRebalanceStrategy.executePlan(null);
    }

    @DataProvider(name="execPlan")
    public Object[][] dpExecPlan() {
        return new Object[][]{
                //       {symb, mktval, price, pos, action, qty, executed},
                //       totalCash, reserveTarget, cashRequired, reserve, left
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},
                        100.0, 0.00, 100.0,   0.0,   0.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, false, 2.0}},
                        122.0, 0.10, 100.0,  22.2, 122.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},
                        123.0, 0.10, 100.0,  22.3,  23.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},
                        122.0, 0.10,   0.0,  22.2, 222.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},
                        0.0, 1.00,   0.0, 100.0, 100.0},
        };
    }

    @DataProvider(name="execPlanFail")
    public Object[][] dpExecPlanFail() {
        return new Object[][]{
                //       {symb, mktval, price, pos, action, qty, executed},
                //       totalCash, reserveTarget, cashRequired, reserve, left
                {new Object[][]{{"SOXL", 100.0,100.0, 1.0, "SELL", 2, false, 2.0}},
                        122.0, 0.10,   0.0,  22.2, 122.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL2", 2, true,  0.0}},
                        0.0, 1.00,   0.0, 100.0, 100.0},
        };
    }

    @Test(dataProvider = "execPlanFail", expectedExceptions = Exception.class)
    public void testPlanExecutionFail(Object[][] stocks,
                                  double totalCash, double cashReserveTarget,
                                  double cashRequired, double cashReserve, double cashLeft)
            throws Exception {
        testPlanExecution(stocks, totalCash, cashReserveTarget, cashRequired, cashReserve, cashLeft);
    }

        @Test(dataProvider = "execPlan")
    public void testPlanExecution(Object[][] stocks,
                                  double totalCash, double cashReserveTarget,
                                  double cashRequired, double cashReserve, double cashLeft)
            throws Exception {

        LocalDate today = LocalDate.parse("2021-01-01");
        LocalDate dt = today.plusDays(-1);

        PortfolioManager portfolioManager = new PortfolioManager();
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setProcessingDate(dt);
        portfolio.setRebalancePeriod(10);
        portfolio.setCashValue(totalCash);
        portfolio.setCashTarget(cashReserveTarget);
        portfolio.setCashReserveTarget(cashReserveTarget);
        portfolio.setLastRebalance(dt);
        List<StockOrder> plan = createPlan(stocks, portfolio);

        SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
        SimulatedOrderExecutor executor = new SimulatedOrderExecutor(portfolio);
        am.setExecutor(executor);

        System.out.println(am.jsonPlan(plan));
        Assert.assertEquals(am.calculateCashRequired(plan), cashRequired);
        Assert.assertEquals(Math.round((portfolio.getCashReserve() - cashReserve) * 100.0), 0);

        am.executePlan(plan);
        Assert.assertEquals(portfolio.getCashValue(), cashLeft);

        for (StockOrder stockOrder : plan) {
            for (Object[] stock : stocks) {
                String symbol= (String) stock[0];
                if (symbol.equals(stockOrder.stockInfo.getSymbol())) {
                    boolean executed = (boolean) stock[6];
                    double position = (double) stock[7];
                    Assert.assertEquals(stockOrder.started, executed);
                    Assert.assertEquals(portfolio.getStockInfoBySymbol(symbol).getPosition(), position);
                }
            }
        }
    }

    private List<StockOrder> createPlan(Object[][] stocks, Portfolio p) {
        List<StockOrder> plan = new ArrayList<>();

        for (Object[] stock : stocks) {
            String symbol= (String) stock[0];
//            double marketValue = (double) stock[1];
            double price = (double) stock[2];
            double position = (double) stock[3];

            String action = (String) stock[4];
            double qty = (int) stock[5];

            StockInfo si = StockInfo.builder()
                    .symbol(symbol)
                    .price(price)
                    .position(position)
                    .build();
            p.add(si);

            Order order = new Order();
            order.action(action);
            order.orderType("MKT");
            order.totalQuantity(qty);

            StockOrder stockOrder = new StockOrder(si, order);
            plan.add(stockOrder);
        }
        return plan;
    }

    // TODO Add tests for multiplier
}
