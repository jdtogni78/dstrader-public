package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.AdjustmentManager;
import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.SimulatedOrderExecutor;
import com.dotstar.dstrader.portfolio.StockInfo;
import com.ib.client.Order;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Test
public class TestAdjustmentManager {
    @DataProvider(name="isDue")
    public Object[][] dpIsDue() {
        return new Object[][]{
                //days, isDue
                {    0, true},
                {    1, false},
                {   -1, true},
        };
    }

    @Test(dataProvider = "isDue")
    public void testIsDue(int days, boolean expected) {
        LocalDate dt = LocalDate.now().plusDays(days);
        Portfolio p = new Portfolio();
        p.setNextUpdate(dt);
        AdjustmentManager am = new AdjustmentManager(p);
        Assert.assertEquals(am.isDueByDate(), expected);
    }

    @DataProvider(name="needsUpdate")
    public Object[][] dpNeedsUpdate() {
        return new Object[][]{
                //symb, mktval, tgt%, devi,  total, rebal, days, isDue, needs
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,    1, false, false},
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,    0,  true, true},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,     1, false, true},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,     0,  true, true},
        };
    }
    @Test(dataProvider = "needsUpdate")
    public void testNeedsUpdate(String symbol, double marketValue, double targetShare, double deviation,
            double totalMarketValue, boolean rebalance,
            int days, boolean isDue, boolean expected) {

        LocalDate dt = LocalDate.now().plusDays(days);
        Portfolio p = new Portfolio();
        p.setCashValue(totalMarketValue-marketValue);
        StockInfo si = StockInfo.builder()
                .symbol(symbol)
                .marketValue(marketValue)
                .targetShare(targetShare)
                .deviationTrigger(deviation)
                .build();
        p.add(si);
        p.setNextUpdate(dt);
        AdjustmentManager am = new AdjustmentManager(p);
        Assert.assertEquals(am.isDueByDate(), isDue);
        Assert.assertEquals(si.needsRebalance(totalMarketValue), rebalance);
        Assert.assertEquals(am.needsUpdate(), expected);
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
        Portfolio p = new Portfolio();
        p.setNextUpdate(dt);
        double allMktValue = 0;
        allMktValue = createStocks(stocks, p);

        p.setCashValue(totalMarketValue-allMktValue);

        AdjustmentManager am = new AdjustmentManager(p);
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
                        so.order.totalQuantity() * so.stockInfo.getPrice();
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
                    .marketValue(marketValue)
                    .targetShare(targetShare)
                    .price(price)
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
    public void testPlanExecutionNoOpenOrders(String status) throws Exception {
        Portfolio p = new Portfolio();
        AdjustmentManager am = p.getAdjustmentManager();
        am.orderStatus(1,status, 1,1,1,1,1,1,1,
                null, 1);
        Assert.assertEquals(am.haveOpenOrders(), false);
    }

    @Test(expectedExceptions = Exception.class, dataProvider = "openStatuses")
    public void testPlanExecutionHasOpenOrders(String status) throws Exception {
        Portfolio p = new Portfolio();
        AdjustmentManager am = p.getAdjustmentManager();
        am.orderStatus(1,status, 1,1,1,1,1,1,1,
                null, 1);
        Assert.assertEquals(am.haveOpenOrders(), true);
        am.executePlan(null);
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
        LocalDate dt = LocalDate.now().plusDays(-1);
        Portfolio p = new Portfolio();
        p.setCashValue(totalCash);
        p.setCashReserveTarget(cashReserveTarget);
        p.setNextUpdate(dt);
        List<StockOrder> plan = createPlan(stocks, p);

        AdjustmentManager am = p.getAdjustmentManager();
        SimulatedOrderExecutor executor = new SimulatedOrderExecutor(p);
        am.setExecutor(executor);

        System.out.println(am.jsonPlan(plan));
        Assert.assertEquals(am.calculateCashRequired(plan), cashRequired);
        Assert.assertEquals(Math.round((p.getCashReserve() - cashReserve) * 100.0), 0);

        am.executePlan(plan);
        Assert.assertEquals(p.getCashValue(), cashLeft);

        for (StockOrder stockOrder : plan) {
            for (Object[] stock : stocks) {
                String symbol= (String) stock[0];
                if (symbol.equals(stockOrder.stockInfo.getSymbol())) {
                    boolean executed = (boolean) stock[6];
                    double position = (double) stock[7];
                    Assert.assertEquals(stockOrder.started, executed);
                    Assert.assertEquals(p.getStockInfoBySymbol(symbol).getPosition(), position);
                }
            }
        }
    }

    private List<StockOrder> createPlan(Object[][] stocks, Portfolio p) {
        List<StockOrder> plan = new ArrayList<>();

        for (Object[] stock : stocks) {
            String symbol= (String) stock[0];
            double marketValue = (double) stock[1];
            double price = (double) stock[2];
            double position = (double) stock[3];

            String action = (String) stock[4];
            double qty = (int) stock[5];

            StockInfo si = StockInfo.builder()
                    .symbol(symbol)
                    .marketValue(marketValue)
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
}
