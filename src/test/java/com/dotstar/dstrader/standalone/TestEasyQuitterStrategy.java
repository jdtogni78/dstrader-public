package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.orders.EasyQuitterStrategy;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.OrderUtils;
import com.ib.client.Order;
import com.ib.client.OrderStatus;
import com.ib.client.OrderType;
import com.ib.client.Types;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import static com.dotstar.dstrader.standalone.TestSimpleRebalanceStrategy.createAndValidatePlan;

@Test
public class TestEasyQuitterStrategy {
    @DataProvider(name="rebalancePlan")
    public Object[][] dpRebalancePlan() {
        Object[][] unrelOU = {{"SOXL", Types.Action.BUY, OrderType.MKT, OrderStatus.Cancelled}};
        Object[][] ouSOXLMktBuy = {{"SOXL", Types.Action.BUY, OrderType.MKT, OrderStatus.Submitted}};
        Object[][] ouSOXLLmtBuy = {{"SOXL", Types.Action.BUY, OrderType.TRAIL, OrderStatus.Submitted}};
        Object[][] ouSOXLLmtSell = {{"SOXL", Types.Action.SELL, OrderType.TRAIL, OrderStatus.Submitted}};
        Object[][] ouSPXLLmtSell = {{"SPXL", Types.Action.SELL, OrderType.TRAIL, OrderStatus.Submitted}};

        return new Object[][]{
                //  {symb, type, mktval, tgt%, price, action, qty},  total, maxOrder, totcost
                {unrelOU, new Object[][]{{"SOXL", "STK", 1000.0, 0.20, 100.0, "BUY",  4.0}}, 10000.00,  500.0,  400.0},
                {unrelOU, new Object[][]{{"SOXL", "STK", 1000.0, 0.20, 100.0, "BUY",  8.0}}, 10000.00,  900.0,  800.0},
                {unrelOU, new Object[][]{{"SOXL", "STK",    0.0, 0.00, 100.0,  "NA", 10.0}}, 10000.00, 1000.0,    0.0},
                {unrelOU, new Object[][]{
                        {"SOXL", "STK", 0.0, 0.0, 100.0, "NA", 0.0},
                        {"SPXL", "STK", 0.0, 0.0, 100.0, "NA", 0.0},
                    }, 10000.0, 1000.0, 0.0},

                {unrelOU, new Object[][]{{"SOXL", "STK", 2000.0, 0.10, 100.0, "SELL", 10.0}}, 10000.00, 1000.0, -1000.0},
                {unrelOU, new Object[][]{{"SOXL", "STK", 2000.0, 0.10, 100.0, "SELL",  5.0}}, 10000.00,  500.0,  -500.0},
//                {unrelOU, new Object[][]{
//                        {"SOXL", "STK", 1000.0, 0.20, 100.0, "NA", 0.0},
//                        {"SPXL", "STK", 9000.0, 0.90, 100.0, "NA", 0.0},
//                    }, 10000.0, 1000.0, 0.0},
                {unrelOU, new Object[][]{
                        {"SOXL", "STK",    0.0, 0.20, 100.0,  "BUY",  9.0},
                        {"SPXL", "STK", 3000.0, 0.20, 100.0, "SELL", 10.0},
                    }, 10000.0, 1000.0, -100.0},
                {unrelOU, new Object[][]{
                        {"SOXL", "STK",    0.0, 0.00, 100.0,   "NA",  0.0},
                        {"SPXL", "STK", 9000.0, 0.80, 100.0, "SELL", 10.0},
                    }, 10000.0, 1000.0, -1000.0},

                {ouSOXLLmtSell, new Object[][]{{"SOXL", "STK", 1000.0, 0.20, 100.0, "BUY", 4.0}}, 10000.00,  500.0,  400.0},
                {ouSOXLLmtBuy,  new Object[][]{{"SOXL", "STK", 1000.0, 0.20, 100.0, "SELL",  5.0}}, 10000.00,  500.0, -500.0},
                {ouSOXLMktBuy,  new Object[][]{{"SOXL", "STK", 1000.0, 0.20, 100.0, "SELL",  5.0}}, 10000.00,  500.0, -500.0},

                {ouSOXLLmtSell, new Object[][]{{"SOXL", "STK", 2000.0, 0.10, 100.0, "NA",   10.0}}, 10000.00, 1000.0,     0.0},
                {ouSOXLLmtBuy,  new Object[][]{{"SOXL", "STK", 2000.0, 0.10, 100.0, "SELL", 10.0}}, 10000.00, 1000.0, -1000.0},

                {ouSOXLLmtSell,  new Object[][]{
                        {"SOXL", "STK", 2000.0, 0.10, 100.0,   "NA", 10.0},
                        {"SPXL", "STK", 3000.0, 0.20, 100.0, "SELL", 10.0},
                }, 10000.0, 1000.0, -1000.0},
                {ouSPXLLmtSell,  new Object[][]{
                        {"SOXL", "STK", 1000.0, 0.20, 100.0,  "BUY",  9.0},
                        {"SPXL", "STK", 3000.0, 0.20, 100.0,   "NA", 10.0},
                }, 10000.0, 1000.0,  900.0},
        };
//  DO NOT TEST:
//        {null, new Object[][]{ // try to overbuy: should not happen as targets dont exceed 100%
//                {"SOXL", "STK", 1000.0, 0.20, 100.0, "BUY", 0.0},
//                {"SPXL", "STK", 8000.0, 0.90, 100.0, "BUY", 0.0},
//        }, 10000.0, 1000.0, 0.0},

    }

    @Test(dataProvider = "rebalancePlan")
    public void testEasyQuitterPlan(Object[][] orderUpdates, Object[][] stocks, double totalMarketValue,
            double maxTrade, double expectedTotalCost)
            throws MissingSymbolException, NoPortfolioException {
        LocalDate dt = LocalDate.now().plusDays(-1);
        IBWrapper ibWrapper = new IBWrapper();
        Portfolio portfolio = new Portfolio();
        portfolio.setMaxSingleOrder(maxTrade/totalMarketValue);
        portfolio.setStrategyName(EasyQuitterStrategy.NAME);

        PortfolioManager pm = new PortfolioManager(ibWrapper, portfolio);
        Assert.assertTrue(pm.getStrategy() instanceof EasyQuitterStrategy);

        TestUtils.createOrderUpdates(orderUpdates, ibWrapper);
        createAndValidatePlan(stocks, totalMarketValue, expectedTotalCost, dt, pm);
    }

    public void testOrder() throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        IBWrapper ibWrapper = new IBWrapper();
        Portfolio portfolio = new Portfolio();
        portfolio.setStrategyName(EasyQuitterStrategy.NAME);
        PortfolioManager pm = new PortfolioManager(ibWrapper, portfolio);
        StockInfo stockInfo = TestUtils.createStockInfo(pm, "SOXL", "STK");
        stockInfo.setPrice(11.0);
        double amount = 100.0;
        Order order = OrderUtils.createTrailingStopOrder(stockInfo, amount); // testing setQuantity actually
        StockOrder stockOrder = new StockOrder(stockInfo, order);
        String message = "expected cost: " + amount + " actual: " + stockOrder.getCost();
        System.out.println("message = " + message);
        System.out.println("amount = " + amount);
        System.out.println("price = " + stockInfo.getPrice());
        System.out.println("quantity = " + order.totalQuantity());
        Assert.assertTrue(amount > stockOrder.getCost());
        Assert.assertTrue(amount - stockOrder.getCost() < stockInfo.getPrice());
    }


}
