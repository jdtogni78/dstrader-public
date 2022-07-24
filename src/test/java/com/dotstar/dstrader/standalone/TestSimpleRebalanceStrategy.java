package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.*;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.orders.*;
import com.ib.client.Decimal;
import com.ib.client.Order;
import com.ib.client.Types;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Test
public class TestSimpleRebalanceStrategy {
    @DataProvider(name="needsUpdate")
    public Object[][] dpNeedsUpdate() {
        return new Object[][]{
                //symb, mktval, tgt%, devi,  total, rebal, days, isDue, needs
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,    0, false, false, "Days since rebalance: 0\n\n"},
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,   -1,  true, true,  "Was due by date\nDays since rebalance: 0\n\n"},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,     0, false, true,  "Needed rebalance: SOXL\nDays since rebalance: 0\n\n"},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,    -1,  true, true,  "Was due by date\nDays since rebalance: 0\n\n"},
        };
    }
    @Test(dataProvider = "needsUpdate")
    public void testNeedsUpdate(String symbol, double marketValue, double targetShare, double deviation,
            double totalMarketValue, boolean rebalance,
            int days, boolean isDue, boolean expected, String reasons) throws MissingSymbolException {

        LocalDateTime today = LocalDateTime.parse("2021-01-01T10:00:00");
        LocalDate dt = today.toLocalDate().plusDays(days);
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
        p.updateTotalMarketValue();

        RunState runState = p.getRunState();
        runState.setRebalancePeriod(10);
        runState.setLastRebalance(dt);
        runState.setProcessingDateTime(today);
        runState.calculateNextUpdate();

        Assert.assertEquals(si.getMarketValue(), marketValue);
        Assert.assertEquals(runState.isDueByDate(), isDue);
        Assert.assertEquals(si.needsRebalance(), rebalance);
        Assert.assertEquals(p.needsUpdate(), expected);
        Assert.assertEquals(p.getReasons(), reasons);
    }


    @DataProvider(name="rebalancePlan")
    public Object[][] dpRebalancePlan() {
        return new Object[][]{
                           //  {symb, mktval, tgt%, price, action, qty},  total, totcost
//                {new Object[][]{{"SOXL", "STK", 100.0, 0.10, 50.0, "NA",   0.0}}, 1000.0, 0.0},
//                {new Object[][]{{"SOXL", "STK", 125.0, 0.10, 50.0, "NA",   0.0}}, 1000.0, 0.0},
//                {new Object[][]{{"SOXL", "STK", 126.0, 0.10, 50.0, "SELL", 1.0}}, 1000.0, -50.0},
//                {new Object[][]{
//                        {"SOXL", "STK", 126.0, 0.10, 50.0, "SELL", 1.0},
//                        {"SPXL", "STK",   0.0, 0.10, 50.0,  "BUY", 2.0},
//                    }, 1000.0, 50.0},

//                [main] 2022-05-16 19:51:54,141 INFO  - LTC Pos=5.67880488 Price=$67.47 Market Value=$383.16 Share=1.6% Target=2.0% Dev=0.4%
//                [main] 2022-05-16 19:51:54,489 INFO  -  LTC BUY MKT IOC qty=-9,223,372,036,854,776,000 tQty= cQty=102.24 estPrice=$67.47 estTotal=-$622,316,825,793,872,700,000.00
                {new Object[][]{{"LTC", "CRYPTO", 383.16, 0.02, 67.47, "BUY", 1.5153401511783013}}, 24270.29, 102.24/*579964169999*/},
        };
    }

    @Test(dataProvider = "rebalancePlan")
    public void testRebalancePlan(Object[][] stocks, double totalMarketValue, double expectedTotalCost) throws MissingSymbolException {
        LocalDate dt = LocalDate.now().plusDays(-1);
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager pm = ibWrapper.getPortfolioManager();
        Portfolio p = pm.getPortfolio();
        p.getRunState().setRebalancePeriod(10);
        p.getRunState().setLastRebalance(dt);
        double allMktValue = createStocks(stocks, p);

        p.setCashValue(totalMarketValue-allMktValue);

        SimpleRebalanceStrategy am = pm.getAdjustmentManager();
        RunState runState = p.getRunState();
        p.getRunState().setProcessingDateTime(LocalDateTime.now());
        Plan plan = am.createRebalancePlan(runState.isDueByDate());
        System.out.println(plan.json());

        double totalCost=0;
        for (Object[] stock : stocks) {
            StockOrder so = null;
            for (StockOrder tmp : plan.getOrders()) {
                if (tmp.stockInfo.getSymbol().equals(stock[0])) {
                    so = tmp;
                    break;
                }
            }
            if (!stock[4].equals("NA")) {
                Assert.assertNotNull(so);
                Assert.assertEquals(stock[5], so.order.action().toString());
                Assert.assertEquals(stock[6], so.getQuantity());
                totalCost += (so.order.action().toString().equals("SELL")?-1:1) * so.getCost();
            }
        }
        Assert.assertEquals(totalCost, expectedTotalCost);
    }

    private double createStocks(Object[][] stocks, Portfolio p) throws MissingSymbolException {
        double allMktValue = 0;
        for (Object[] stock : stocks) {
            String symbol = (String) stock[0];
            String type   = (String) stock[1];
            double marketValue = (double) stock[2];
            double targetShare = (double) stock[3];
            double price = (double) stock[4];

            StockInfo si = StockInfo.builder()
                    .symbol(symbol)
                    .type(Types.SecType.valueOf(type))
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
                {"PendingCancel"},
        };
    }

    @DataProvider(name="openStatuses")
    public Object[][] dpOpenStatuses() {
        return new Object[][]{
                {"ApiPending"},
                {"Inactive"},
                {"PendingSubmit"},
                {"PreSubmitted"},
                {"Submitted"},
        };
    }

    @Test(dataProvider = "closedStatuses")
    public void testPlanExecutionNoOpenOrders(String status) {
        IBWrapper ibWrapper = new IBWrapper();
        OrderStatusController osc = new OrderStatusController(ibWrapper);
        osc.orderStatus(1, status,1, 1, 1, 1, 1,
                1, 1, null, 1);
        Assert.assertFalse(osc.hasOpenOrders());
    }

    @Test(expectedExceptions = HasOpenOrderException.class, dataProvider = "openStatuses")
    public void testPlanExecutionHasOpenOrders(String status) throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        OrderStatusController osc = ibWrapper.getOrderStatusController();
        osc.orderStatus(1, status, 1,1,1,1,1,1,1,
                null, 1);
        Assert.assertTrue(osc.hasOpenOrders());

        LocalDateTime nowDT = LocalDateTime.now();
        RunState runState = portfolioManager.getPortfolio().getRunState();
        runState.setProcessingDateTime(nowDT);
        runState.setRebalancePeriod(1);

        SimpleRebalanceStrategy simpleRebalanceStrategy = portfolioManager.getAdjustmentManager();
        simpleRebalanceStrategy.executePlan(new Plan());
    }

    @DataProvider(name="execPlan")
    public Object[][] dpExecPlan() {
        return new Object[][]{
                //       {symb, mktval, price, pos, action, qty, executed, new pos},
                //       maxSingleOrder, totalCash, reserveTarget, cashRequired, reserve, left
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},
                        0.5,   100.0, 0.00, 100.0,   0.0,   0.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, false, 2.0}},
                        0.45,  122.0, 0.10, 100.0,  22.2, 122.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},
                        0.449, 123.0, 0.10, 100.0,  22.3,  23.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},
                        0.45,  122.0, 0.10,   0.0,  22.2, 222.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},
                        1.0,     0.0, 1.00,   0.0, 100.0, 100.0},
        };
    }

    @DataProvider(name="execPlanFail")
    public Object[][] dpExecPlanFail() {
        return new Object[][]{
                // {symb, mktval, price, pos, action, qty, executed, new pos},
                //  maxSingleOrder, totalCash, reserveTarget, cashRequired, reserve, left
                {new Object[][]{{"SOXL", 100.0,100.0, 1.0, "SELL", 2, false, 2.0}},
                        0.9,    122.0, 0.10,   0.0,  22.2, 122.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0,"SELL2", 2, true,  0.0}},
                        0.1,      0.0, 1.00,   0.0, 100.0, 100.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},
                        0.49,   100.0, 0.00, 100.0,   0.0,   0.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},
                        1.0,      0.0, 0.00, 100.0,   0.0,   0.0},
        };
    }

    @Test(dataProvider = "execPlanFail", expectedExceptions = {
            InvalidOrderSizeException.class,
            InvalidOrderQuantityException.class,
            InvalidOrderActionException.class,
            InsufficientCashException.class
    })
    public void testPlanExecutionFail(Object[][] stocks,
                                  double maxSingleOrder, double totalCash, double cashReserveTarget,
                                  double cashRequired, double cashReserve, double cashLeft)
            throws Exception {
        planExecution(stocks, maxSingleOrder, totalCash, cashReserveTarget, cashRequired, cashReserve, cashLeft, false);
    }

    @Test(dataProvider = "execPlan")
    public void testPlanExecution(Object[][] stocks,
                                  double maxSingleOrder, double totalCash, double cashReserveTarget,
                                  double cashRequired, double cashReserve, double cashLeft)
            throws Exception {
        planExecution(stocks, maxSingleOrder, totalCash, cashReserveTarget, cashRequired, cashReserve, cashLeft, true);
    }

    private void planExecution(Object[][] stocks,
                               double maxSingleOrder, double totalCash, double cashReserveTarget,
                               double cashRequired, double cashReserve, double cashLeft, boolean allowSellOnly)
            throws Exception {
        LocalDateTime today = LocalDateTime.parse("2021-01-01T10:00:00");
        LocalDateTime dt = today.plusDays(-1);

        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        Portfolio portfolio = portfolioManager.getPortfolio();

        portfolio.getRunState().setProcessingDateTime(dt);
        portfolio.getRunState().setRebalancePeriod(10);
        portfolio.getRunState().setLastRebalance(dt.toLocalDate());

        portfolio.setMaxSingleOrder(maxSingleOrder);
        portfolio.setCashValue(totalCash);
        portfolio.setCashTarget(cashReserveTarget);
        portfolio.setCashReserveTarget(cashReserveTarget);
        Plan plan = createPlan(stocks, portfolio);

        SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
        am.setAllowSellOnly(allowSellOnly);
        SimulatedOrderExecutor executor = new SimulatedOrderExecutor(portfolio);
        am.setExecutor(executor);

        System.out.println("available cash = " + portfolio.getAvailableCash());
        System.out.println(plan.json());

        am.executePlan(plan);
        Assert.assertEquals(plan.calculateCashRequired(), cashRequired);
        Assert.assertEquals(portfolio.getCashValue(), cashLeft);
        Assert.assertEquals(Math.round((portfolio.getCashReserve() - cashReserve) * 100.0), 0);

        for (StockOrder stockOrder : plan.getOrders()) {
            boolean found = false;
            for (Object[] stock : stocks) {
                String symbol= (String) stock[0];
                if (symbol.equals(stockOrder.stockInfo.getSymbol())) {
                    found = true;
                    boolean executed = (boolean) stock[6];
                    double position = (double) stock[7];
                    Assert.assertEquals(stockOrder.started, executed);
                    Assert.assertEquals(portfolio.getStockInfoBySymbol(symbol).getPosition(), position);
                }
            }
            Assert.assertTrue(found, "Symbol " + stockOrder.stockInfo.getSymbol() + " not found");
        }
    }

    private Plan createPlan(Object[][] stocks, Portfolio p) throws MissingSymbolException {
        Plan plan = new Plan();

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
            order.totalQuantity(Decimal.get(qty));

            StockOrder stockOrder = new StockOrder(si, order);
            plan.add(stockOrder);
        }
        return plan;
    }

    // TODO Add tests for multiplier

}
