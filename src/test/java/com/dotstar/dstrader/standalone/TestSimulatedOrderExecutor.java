package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.history.Simulator;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.orders.OrderUtils;
import com.dotstar.dstrader.portfolio.orders.SimulatedOrderExecutor;
import com.ib.client.*;
import org.jetbrains.annotations.NotNull;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static com.dotstar.dstrader.IBWrapper.log;
import static com.ib.client.Types.Action.BUY;
import static com.ib.client.Types.Action.SELL;
import static com.ib.client.Types.SecType.STK;

@Test
public class TestSimulatedOrderExecutor {
    @DataProvider(name="trailingOrders")
    public Object[][] dpTrailingOrders() {
        double sellStop = 90.00;
        double buyStop = 110.00;
        return new Object[][]{
                // no changes - base case
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, false}, // today

                // SELL CASES
                // yday low - dont trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00,  90.09, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, false}, // today
                // yday close - dont trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00, 100.00,  90.09, // yesterday
                        100.00, 100.00, 100.00, 100.00, false}, // today

                // yday low trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00,  90.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, true}, // today
                // yday close trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00, 100.00,  90.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, true}, // today
                // tday close trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00,  90.00, 100.00, true}, // today
                // tday close trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00,  90.00, false}, // today
                // price trigger
                {"SOXL", "STK", -1, 0.1, sellStop,  90.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, true}, // today

                // yday open no trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                         90.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, false}, // today
                // tday open trigger
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                         90.00, 100.00,  90.00, 100.00, true}, // today


                // BUY CASES
                // yday low - dont trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        100.00, 100.00, 109.09, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, false}, // today
                // yday close - dont trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        100.00, 100.00, 100.00, 109.09, // yesterday
                        100.00, 100.00, 100.00, 100.00, false}, // today

                // yday low trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        100.00, 110.01, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, true}, // today
                // yday close trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        100.00, 100.00, 100.00, 110.01, // yesterday
                        100.00, 100.00, 100.00, 100.00, true}, // today
                // tday close trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 110.01, 100.00, 100.00, true}, // today
                // tday close trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 110.01, false}, // today
                // price trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 110.01,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, true}, // today

                // yday open no trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        110.01, 100.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, false}, // today
                // tday open trigger
                {"SOXL", "STK", 1, 0.1, buyStop, 100.00,
                        100.00, 100.00, 100.00, 100.00, // yesterday
                        110.01, 100.00, 100.00, 100.00, true}, // today


                // strategies differ (max first vs min first)
                {"SOXL", "STK", -1, 0.1, sellStop, 100.00,
                        100.00, 120.00, 100.00, 100.00, // yesterday
                        100.00, 100.00, 100.00, 100.00, true}, // today
        };
    }

    @Test(dataProvider = "trailingOrders")
    public void testShouldExecutePendingTrailingOrder(
            String symbol, String type, int quantity, double trailingPct,
            double stopPrice, double price,
            double ydayOpen, double ydayHigh, double ydayLow, double ydayClose,
            double tdayOpen, double tdayHigh, double tdayLow, double tdayClose,
            boolean shouldTrigger
    ) throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        IBWrapper ibWrapper = new IBWrapper();
        Portfolio portfolio = new Portfolio();

        PriceCache priceCache = PriceCache.mainCache();
        priceCache.clear();

        LocalDateTime today = LocalDate.of(2010,11,12).atTime(10,0);
        LocalDateTime lastDay = today.plusDays(-1);

        priceCache.put(symbol, lastDay, TestUtils.createBar(lastDay, ydayOpen, ydayHigh, ydayLow, ydayClose));
        priceCache.put(symbol, today, TestUtils.createBar(today, tdayOpen, tdayHigh, tdayLow, tdayClose));
        priceCache.setCachedPrices(symbol, lastDay, today);

        Simulator simulator = new Simulator(portfolio, priceCache, ibWrapper.getOrderStatusController());
        SimulatedOrderExecutor executor = simulator.getOrderExecutor();

        StockOrder stockOrder = TestUtils.createStockTrailingOrder(ibWrapper.getPortfolioManager(), symbol, type, quantity,
                price, trailingPct);
        stockOrder.order.trailStopPrice(stopPrice);

        boolean should = executor.shouldExecutePendingOrder(lastDay, today, stockOrder);
        System.out.println("should = " + should);
        Assert.assertEquals(should, shouldTrigger);
    }

    @DataProvider(name="createTrailingOrders")
    public Object[][] dpCreateTrailingOrders() {
        return new Object[][]{
                //symbol, dollarAmount, price, quantity,
                {"SPXL", "STK",  200.0, 100.00, 2.0, BUY},
                {"SPXL", "STK",  200.0, 110.00, 1.0, BUY}, // round for STK
                {"SPXL", "STK",  200.0, 50.00, 4.0, BUY},
                {"SPXL", "STK", -200.0, 100.00, 2.0, SELL}, // sell
                {"FTBX", "FUND",  150.0, 100.00, 1.5, BUY}, // use cashQty
        };
    }

    @Test(dataProvider = "createTrailingOrders")
    public void testCreateTrailingOrder(String symbol, String type, double dollarAmount,
                                         double price, double quantity, Types.Action action
    ) throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo, InsufficientCashException,
            InvalidOrderTypeException, RunnableException, OrderIdException, UnsupportedOrderActionException {
        IBWrapper ibWrapper = new IBWrapper();
        Portfolio portfolio = new Portfolio();
        portfolio.setCashValue(1000.0);
        Simulator simulator = new Simulator(portfolio, PriceCache.mainCache(), ibWrapper.getOrderStatusController());
        SimulatedOrderExecutor executor = simulator.getOrderExecutor();

        double trailingPct = 10.0;
        double stopPrice = 10.0;
        StockOrder stockOrder = TestUtils.createStockTrailingOrder(ibWrapper.getPortfolioManager(), symbol, type,
                dollarAmount, price, trailingPct);
        stockOrder.stockInfo.setPrice(price);
        stockOrder.order.trailStopPrice(stopPrice);
        stockOrder.order.totalQuantity(Decimal.get(dollarAmount/price));

        @NotNull StockOrder mktSO = executor.createTrailingTriggeredOrder(stockOrder);
        Order mktOrder = mktSO.order;

        TestUtils.logOrder(stockOrder.order);
        TestUtils.logOrder(mktOrder);

        Assert.assertEquals(mktOrder.action(), stockOrder.order.action());
        Assert.assertEquals(stockOrder.order.action(), action);
        Assert.assertEquals(mktOrder.orderType(), OrderType.MKT);
        Assert.assertEquals(mktOrder.trailingPercent(), IBWrapper.UNDEF_DOUBLE);
        if (Types.SecType.valueOf(type).equals(STK)) {
            Assert.assertEquals(mktOrder.totalQuantity().value().doubleValue(), quantity);
        } else {
            Assert.assertEquals(mktOrder.cashQty(), quantity * 100.0);
        }
        Assert.assertEquals(mktSO.getQuantity(), quantity);
        Assert.assertEquals(mktOrder.trailStopPrice(), IBWrapper.UNDEF_DOUBLE);
    }

    @DataProvider(name="triggerTrailingOrders")
    public Object[][] dpTriggerTrailingOrders() {
        return new Object[][]{
                //symbol, type,  trailBy, amount, price1,  low1, high1, stop1, price2, low2, high2, stop2, should trigger
                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 100.0, 110.0, 100.0, 100.0, 100.0, 110.0, false},
                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 110.0, 110.0, 100.0, 100.0, 110.0, 110.0, false}, // high on day 1 & 2 are close
                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 100.0, 110.0, 105.0, 100.0, 110.0, 110.0, false}, // another regular day
                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 100.0, 110.0,  92.0,  90.0,  95.0,  99.0, false}, // new stop is lower

                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 111.0, 110.0, 100.0, 100.0, 110.0, 110.0, true}, // high on day 1 triggers
                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 110.0, 110.0, 100.0, 100.0, 111.0, 110.0, true}, // high on day 2 triggers
                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 110.0, 110.0, 111.0, 100.0, 110.0, 110.0, true}, // price on day 2 triggers
                {"SPXL", "STK",     0.10,  500.0,  100.0, 100.00, 100.0, 110.0, 100.0,  90.0, 100.0,  99.0, true}, // low on day 2 triggers (new stop)

                {"SPXL", "STK",     0.10,  -500.0,  100.0, 100.00, 100.0,  90.0, 100.0, 100.0, 100.0,  90.0, false},
                {"SPXL", "STK",     0.10,  -500.0,  100.0,  91.00, 100.0,  90.0, 100.0,  91.0, 100.0,  90.0, false}, // low on day 1 & 2 are close
                {"SPXL", "STK",     0.10,  -500.0,  100.0, 100.00, 100.0,  90.0, 100.0, 100.0, 110.0,  99.0, false}, // new stop higher

                {"SPXL", "STK",     0.10,  -500.0,  100.0,  90.00, 100.0,  90.0, 100.0, 100.0, 100.0,  90.0, true}, // low on day 1 triggers
                {"SPXL", "STK",     0.10,  -500.0,  100.0, 100.00, 100.0,  90.0, 100.0,  90.0, 100.0,  90.0, true}, // low on day 2 triggers
                {"SPXL", "STK",     0.10,  -500.0,  100.0, 100.00, 100.0,  90.0,  90.0, 100.0, 100.0,  90.0, true}, // price on day 2 triggers
                {"SPXL", "STK",     0.10,  -500.0,  100.0, 100.00, 100.0,  90.0, 100.0, 100.0, 120.0, 108.0, true}, // high on day 2 triggers (new stop)
        };
    }

    @Test(dataProvider = "triggerTrailingOrders")
    public void testShouldTriggerTrailOrder(String symbol, String type, double trailBy, double amt,
                                            double price1, double low1, double high1, double stop1,
                                            double price2, double low2, double high2, double stop2,
                                            boolean expected)
            throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        IBWrapper ibWrapper = new IBWrapper();
        Portfolio portfolio = new Portfolio();
        portfolio.setCashValue(1000.0);
        PriceCache priceCache = PriceCache.testCache();
        Simulator simulator = new Simulator(portfolio, priceCache, ibWrapper.getOrderStatusController());
        SimulatedOrderExecutor executor = simulator.getOrderExecutor();

        StockInfo stockInfo = TestUtils.createStockInfo(ibWrapper.getPortfolioManager(), symbol, type);

        LocalDateTime lastDay = LocalDateTime.of(2010,11,12,10,0);
        LocalDateTime today   = lastDay.plusDays(1);

        addCacheDay(priceCache, lastDay, symbol, low1, high1, low1, high1);
        addCacheDay(priceCache, today,   symbol, low2, high2, low2, high2);

        stockInfo.setDeviationTrigger(trailBy);
        stockInfo.setPrice(price1);
        Order order = OrderUtils.createTrailingStopOrder(stockInfo, amt);
        OrderUtils.printOrder(order);

        double err = 0.0001;
        Assert.assertTrue(Math.abs(order.trailStopPrice() - stop1) < err,
                "stop1=" + stop1 + ", trailStopPrice=" + order.trailStopPrice());

        stockInfo.setPrice(price2);
        StockOrder stockOrder = new StockOrder(stockInfo, order);
        boolean shouldTrigger = executor.shouldTriggerTrailOrder(stockOrder, lastDay, today);

        Assert.assertEquals(shouldTrigger, expected);
        Assert.assertTrue(Math.abs(order.trailStopPrice() - stop2) < err,
                "stop2=" + stop2 + ", trailStopPrice=" + order.trailStopPrice());
    }

    @DataProvider(name="triggerTrailingOrdersMultiDay")
    public Object[][] dpTriggerTrailingOrdersMultiDay() {
        return new Object[][]{
                //symbol, type,  trailBy, amount, {price, stop, expected}
                {"SPXL", "STK",     0.10,  500.0, new Object[][]{
                        {100.0, 110.0, false},
                        {110.0, 110.0, false},
                        {105.0, 110.0, false},
                        {111.0, 110.0, true}
                }},
                {"SPXL", "STK",     0.10,  500.0, new Object[][]{
                        {100.0, 110.0, false},
                        { 90.0,  99.0, false},
                        { 93.0,  99.0, false},
                        { 80.0,  88.0, false},
                        {100.0,  88.0, true}}},
                {"SPXL", "STK",     0.10,  -500.0, new Object[][]{
                        {100.0,  90.0, false},
                        { 91.0,  90.0, false},
                        { 95.0,  90.0, false},
                        { 90.0,  90.0, true}
                }},
                {"SPXL", "STK",     0.10,  -500.0, new Object[][]{
                        {100.0, 90.0, false},
                        {110.0, 99.0, false},
                        {102.0, 99.0, false},
                        {120.0,108.0, false},
                        {100.0,108.0, true}}},
        };
    }

    @Test(dataProvider = "triggerTrailingOrdersMultiDay")
    public void testShouldTriggerTrailOrdersMultiDay(String symbol, String type, double trailBy, double amt,
                                            Object[][] data)
            throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        IBWrapper ibWrapper = new IBWrapper();
        Portfolio portfolio = new Portfolio();
        portfolio.setCashValue(1000.0);
        PriceCache priceCache = PriceCache.testCache();
        Simulator simulator = new Simulator(portfolio, priceCache, ibWrapper.getOrderStatusController());
        SimulatedOrderExecutor executor = simulator.getOrderExecutor();
        LocalDateTime start = LocalDateTime.of(2010,11,12,10,0);

        double err = 0.0001;
        for (int i = 0; i < data.length; i ++ ) {
            double price = (double) data[i][0];
            LocalDateTime today = start.plusDays(i);
            addCacheDay(priceCache, today, symbol, price, price, price, price);
        }

        StockInfo stockInfo = TestUtils.createStockInfo(ibWrapper.getPortfolioManager(), symbol, type);

        stockInfo.setDeviationTrigger(trailBy);
        stockInfo.setPrice((Double) data[0][0]);
        Order order = OrderUtils.createTrailingStopOrder(stockInfo, amt);
        StockOrder stockOrder = new StockOrder(stockInfo, order);
        OrderUtils.printOrder(order);


        for (int i = 1; i < data.length; i ++ ) {
            LocalDateTime yesterday = start.plusDays(i-1);
            LocalDateTime today = yesterday.plusDays(1);
            double price = (double) data[i][0];
            double stop = (double) data[i][1];
            boolean expected = (boolean) data[i][2];

            log.info("today=" + today);
            stockInfo.setPrice(price);
            boolean shouldTrigger = executor.shouldTriggerTrailOrder(stockOrder, yesterday, today);

            Assert.assertEquals(shouldTrigger, expected);
            Assert.assertTrue(Math.abs(order.trailStopPrice() - stop) < err,
                    "stop2=" + stop + ", trailStopPrice=" + order.trailStopPrice());
        }
    }

    @NotNull
    private LocalDateTime addCacheDay(PriceCache priceCache, LocalDateTime date, String symbol,
                                      double open, double close, double low, double high) {
        Bar bar = new Bar(symbol, open, high, low, close, Decimal.get(5),6, Decimal.get(7.0));
        priceCache.put(symbol, date, bar);
        priceCache.setCachedPrices(symbol, date, date);
        return date;
    }

}
