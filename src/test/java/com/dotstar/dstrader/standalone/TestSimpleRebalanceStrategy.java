package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.*;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.history.Simulator;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.orders.*;
import com.ib.client.Decimal;
import com.ib.client.Order;
import com.ib.client.OrderType;
import com.ib.client.Types;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;

@Test
public class TestSimpleRebalanceStrategy {
    Logger log = org.apache.logging.log4j.LogManager.getLogger();

    @DataProvider(name="rebalancePlan")
    public Object[][] dpRebalancePlan() {
        return new Object[][]{
               //  {symb, type, mktval, tgt%, price, action, qty},  total, totcost
                {new Object[][]{{"SOXL", "STK", 100.0, 0.10, 50.0, "NA",   0.0}}, 1000.0, 0.0},
                {new Object[][]{{"SOXL", "STK", 125.0, 0.10, 50.0, "NA",   0.0}}, 1000.0, 0.0},
                {new Object[][]{{"SOXL", "STK", 126.0, 0.10, 50.0, "SELL", 1.0}}, 1000.0, -50.0},
                {new Object[][]{
                        {"SOXL", "STK", 126.0, 0.10, 50.0, "SELL", 1.0},
                        {"SPXL", "STK",   0.0, 0.10, 50.0,  "BUY", 2.0},
                    }, 1000.0, 50.0},

//                {new Object[][]{ // Should not happen as targets % never exceed 100%
//                        {"SOXL", "STK", 500.0, 0.60, 50.0,  "BUY", 1.0},
//                        {"SPXL", "STK", 500.0, 0.60, 50.0,  "NA", 1.0},
//                }, 1000.0, 50.0},

//                [main] 2022-05-16 19:51:54,141 INFO  - LTC Pos=5.67880488 Price=$67.47 Market Value=$383.16 Share=1.6% Target=2.0% Dev=0.4%
//                [main] 2022-05-16 19:51:54,489 INFO  -  LTC BUY MKT IOC qty=-9,223,372,036,854,776,000 tQty= cQty=102.24 estPrice=$67.47 estTotal=-$622,316,825,793,872,700,000.00
                {new Object[][]{{"LTC", "CRYPTO", 383.16, 0.02, 67.47, "BUY", 1.5153401511783013}}, 24270.29, 102.24/*579964169999*/},
        };
    }

    @Test(dataProvider = "rebalancePlan")
    public void testRebalancePlan(Object[][] stocks, double totalMarketValue, double expectedTotalCost) throws MissingSymbolException, NoPortfolioException {
        LocalDate dt = LocalDate.now().plusDays(-1);
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager pm = ibWrapper.getPortfolioManager();
        Assert.assertTrue(pm.getStrategy() instanceof SimpleRebalanceStrategy);

        createAndValidatePlan(stocks, totalMarketValue, expectedTotalCost, dt, pm);
    }

    protected static void createAndValidatePlan(Object[][] stocks, double totalMarketValue, double expectedTotalCost, LocalDate dt, PortfolioManager pm) throws MissingSymbolException, NoPortfolioException {
        Portfolio p = pm.getPortfolio();
        p.getRunState().setRebalancePeriod(10);
        p.getRunState().setLastRebalance(dt);
        double allMktValue = createStocks(stocks, p);

        p.setCashValue(totalMarketValue - allMktValue);

        BaseStrategy am = pm.getStrategy();
        RunState runState = p.getRunState();
        p.getRunState().setProcessingDateTime(LocalDateTime.now());
        Plan plan = am.createTradingPlan(runState.isDueByDate());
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
            System.out.println("Validating " + stock[0]);
            if (!stock[5].equals("NA")) {
                Assert.assertNotNull(so);
                Assert.assertEquals(so.order.action().toString(), stock[5]);
                Assert.assertEquals(so.getQuantity(), stock[6]);
                totalCost += (so.order.action().toString().equals("SELL")?-1:1) * so.getCost();
            } else {
                Assert.assertNull(so);
            }
        }
        Assert.assertEquals(totalCost, expectedTotalCost);
    }

    protected static double createStocks(Object[][] stocks, Portfolio p) throws MissingSymbolException {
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
        PortfolioManager pm = ibWrapper.getPortfolioManager();
        Assert.assertTrue(pm.getStrategy() instanceof SimpleRebalanceStrategy);
        OrderStatusController osc = ibWrapper.getOrderStatusController();
        osc.orderStatus(1, status, 1,1,1,1,1,1,1,
                null, 1);
        Assert.assertTrue(osc.hasOpenOrders());

        LocalDateTime nowDT = LocalDateTime.now();
        RunState runState = pm.getPortfolio().getRunState();
        runState.setProcessingDateTime(nowDT);
        runState.setRebalancePeriod(1);

        BaseStrategy strategy = pm.getStrategy();
        strategy.executePlan(new Plan());
    }

    @DataProvider(name="execPlanFail")
    public Object[][] dpExecPlanFail() {
        return new Object[][]{
                // {symb, mktval, price, pos, action, qty, executed, new pos},
                //  maxSingleOrder, totalCash, reserveTarget, cashRequired, reserve, value, max last year, available
                {new Object[][]{{"SOXL", 100.0,100.0, 1.0, "SELL", 2, false, 2.0}}, 0.9,    122.0, 0.10, 0.10,   0.0,  22.2, 122.0, 30.0,  77.6, "Trying to sell (2.0) more than position: 1.0"},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0,"SELL2", 2, true,  0.0}}, 0.1,      0.0, 1.00, 1.00,   0.0, 100.0, 100.0, 30.0,   0.0, "invalid order action null on order id 0"},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}}, 0.49,   100.0, 0.00, 0.00, 100.0,   0.0,   0.0, 30.0,  70.0, "Order violates max single order"},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}}, 1.0,      0.0, 0.00, 0.00, 100.0,   0.0,   0.0, 30.0,   0.0, "Order will violate cash"},
        };
    }

    @Test(dataProvider = "execPlanFail", expectedExceptions = {
            InvalidOrderSizeException.class,
            InvalidOrderQuantityException.class,
            UnsupportedOrderActionException.class,
            InsufficientCashException.class
    })
    public void testPlanExecutionFail(Object[][] stocks,
                                      double maxSingleOrder, double totalCash, double cashTarget, double reserveTarget,
                                      double cashRequired, double cashReserve, double cashValue,
                                      double cashMaxLastYear, double cashAvailable, String msg)
            throws Exception {
        try {
            planExecution(stocks, maxSingleOrder, totalCash, cashTarget, reserveTarget, cashRequired, cashReserve, cashValue,
                    cashMaxLastYear, cashAvailable, false);
            Assert.fail("Expected exception");
        } catch (Exception e) {
            e.printStackTrace();
            Assert.assertTrue(e.getMessage().contains(msg));
            throw e;
        }
    }

    @DataProvider(name="execPlan")
    public Object[][] dpExecPlan() {
        return new Object[][]{
                //       {symb, mktval, price, pos, action, qty, executed, new pos},
                //       maxSingleOrder, totalCash, cashTarget, reserveTarget, cashRequired, reserve, value, max last year, available

                // base case with 4 existing positions & cash - how cash target/reserve and max last year impact cash available
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},  0.5,   130.0, 0.00, 0.00, 100.0,   0.0,  30.0, 30.0, 100.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},  0.449, 130.0, 0.05, 0.05, 100.0,  11.5,  30.0, 30.0, 100.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},  0.449, 130.0, 0.05, 0.05, 100.0,  11.5,  30.0, -1.0, 107.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, true,  4.0}},  0.5,   130.0, 0.00, 0.00, 100.0,   0.0,  30.0, -1.0, 130.0},

                // cases with 2 positions where there is not enough cash to buy -
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, false, 2.0}},  0.45,  120.0, 0.00, 0.00, 100.0,   0.0, 120.0, 21.0,  99.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, false, 2.0}},  0.45,  120.0, 0.05, 0.05, 100.0,  11.0, 120.0, 20.0,  98.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, false, 2.0}},  0.45,  120.0, 0.10, 0.00, 100.0,   0.0, 120.0, 20.0,  98.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, false, 2.0}},  0.45,  120.0, 0.10, 0.00, 100.0,   0.0, 120.0, -1.0,  98.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "BUY",  2, false, 2.0}},  0.45,  120.0, 0.10, 0.00, 100.0,   0.0, 120.0, 23.0,  97.0},

                // cases for sell - always sells
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},  0.45,  120.0, 0.10, 0.10,   0.0,  22.0, 220.0, 30.0,  76.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},  1.0,     0.0, 1.00, 1.00,   0.0, 100.0, 100.0, 30.0,   0.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},  0.45,  120.0, 0.10, 0.10,   0.0,  22.0, 220.0, -1.0,  76.0},
                {new Object[][]{{"SOXL", 100.0, 50.0, 2.0, "SELL", 2, true,  0.0}},  1.0,     0.0, 1.00, 1.00,   0.0, 100.0, 100.0, -1.0,   0.0},
        };
    }

    @Test(dataProvider = "execPlan")
    public void testPlanExecution(Object[][] stocks,
                                  double maxSingleOrder, double totalCash, double cashTarget, double reserveTarget,
                                  double cashRequired, double cashReserve, double cashValue,
                                  double cashMaxLastYear, double cashAvailable)
            throws Exception {
        planExecution(stocks, maxSingleOrder, totalCash, cashTarget, reserveTarget, cashRequired, cashReserve, cashValue,
                cashMaxLastYear, cashAvailable, true);
    }

    private void planExecution(Object[][] stocks,
                               double maxSingleOrder, double totalCash, double cashTarget, double reserveTarget,
                               double cashRequired, double cashReserve, double cashValue,
                               double cashMaxLastYear, double cashAvailable,
                               boolean allowSellOnly)
            throws Exception {
        System.out.println("planExecution " +
                "\n  stocks = " + java.util.Arrays.deepToString(stocks) +
                ", \n  maxSingleOrder = " + maxSingleOrder +
                ", \n  totalCash = " + totalCash +
                ", \n  cashTarget = " + cashTarget +
                ", \n  reserveTarget = " + reserveTarget +
                ", \n  cashRequired = " + cashRequired +
                ", \n  cashReserve = " + cashReserve +
                ", \n  cashValue = " + cashValue +
                ", \n  cashMaxLastYear = " + cashMaxLastYear +
                ", \n  cashAvailable = " + cashAvailable +
                ", \n  allowSellOnly = " + allowSellOnly);
        LocalDateTime today = LocalDateTime.parse("2021-01-01T10:00:00");
        LocalDateTime dt = today.plusDays(-1);

        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager pm = ibWrapper.getPortfolioManager();
        Assert.assertTrue(pm.getStrategy() instanceof SimpleRebalanceStrategy);

        Portfolio portfolio = pm.getPortfolio();
        if (cashMaxLastYear >= 0)
            portfolio.setUseMaxCashLastYear(true);
        portfolio.setMaxCashLastYear(cashMaxLastYear);

        portfolio.getRunState().setProcessingDateTime(dt);
        portfolio.getRunState().setRebalancePeriod(10);
        portfolio.getRunState().setLastRebalance(dt.toLocalDate());

        portfolio.setMaxSingleOrder(maxSingleOrder);
        portfolio.setCashValue(totalCash);
        portfolio.setCashTarget(cashTarget);
        portfolio.setCashReserveTarget(reserveTarget);
        Plan plan = createPlan(stocks, portfolio);

        BaseStrategy strategy = pm.getStrategy();
        strategy.setAllowSellOnly(allowSellOnly);
        Simulator simulator = new Simulator(portfolio, null, ibWrapper.getOrderStatusController());
        SimulatedOrderExecutor executor = simulator.getOrderExecutor();
        strategy.setExecutor(executor);

        System.out.println("  * available cash = " + portfolio.getCashAvailableForTrades());
        Assert.assertEquals(portfolio.getCashAvailableForTrades(), cashAvailable, "cashAvailable");
        System.out.println(plan.json());

        strategy.executePlan(plan);
        Assert.assertEquals(plan.calculateCashRequired(), cashRequired, "cashRequired");
        Assert.assertEquals(portfolio.getCashValue(), cashValue, "cashValue");
        System.out.println("total market value = " + portfolio.getTotalMarketValue());
        String message = "cashReserve expected " + cashReserve + ", found " + portfolio.getCashReserve();
        System.out.println("message = " + message);
        Assert.assertEquals(Math.round((portfolio.getCashReserve() - cashReserve) * 100.0), 0,
                message);

        for (StockOrder stockOrder : plan.getOrders()) {
            boolean found = false;
            for (Object[] stock : stocks) {
                String symbol= (String) stock[0];
                if (symbol.equals(stockOrder.stockInfo.getSymbol())) {
                    found = true;
                    boolean executed = (boolean) stock[6];
                    double position = (double) stock[7];
                    Assert.assertEquals(stockOrder.started, executed, "executed");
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
            order.orderType(OrderType.MKT);
            order.totalQuantity(Decimal.get(qty));
            order.account(p.getAccountName());

            StockOrder stockOrder = new StockOrder(si, order);
            plan.add(stockOrder);
        }
        return plan;
    }

    // TODO Add tests for multiplier
    public void testCosts() {


    }
}
