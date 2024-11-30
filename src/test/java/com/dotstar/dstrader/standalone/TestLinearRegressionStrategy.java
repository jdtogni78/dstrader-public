package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.model.LevelInfo;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.history.LinearRegressionHistoryManager;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.LinearRegressionStrategy;
import com.ib.client.Order;
import com.ib.client.OrderType;
import com.ib.client.Types;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDateTime;

import static com.dotstar.dstrader.IBWrapper.UNDEF_DOUBLE;
import static com.ib.client.Types.Action.BUY;
import static com.ib.client.Types.Action.SELL;
import static org.mockito.Mockito.*;

@Test
public class TestLinearRegressionStrategy {

    @Mock private PortfolioManager portfolioManager;
    @Mock private IBWrapper ibWrapper;
    @Mock private HistoryManager historyManager;
    
    private LinearRegressionStrategy strategy;
    private Portfolio portfolio;
    private static final String TEST_SYMBOL = "AAPL";
    private static final String TEST_ALT_SYMBOL = "SPXL";
    private StockInfo testStockInfo;
    private StockInfo altStockInfo;

    @BeforeMethod
    void setUp() throws MissingSymbolException, NoPriceException, RunnableException, FileNotFoundException {
        MockitoAnnotations.openMocks(this);
        portfolioManager = mock(PortfolioManager.class);
        
        // Setup portfolio
        portfolio = new Portfolio();
        portfolio.setCashValue(10000.0);
        portfolio.getRunState().setProcessingDateTime(LocalDateTime.now());
        
        // Setup stock info
        testStockInfo = StockInfo.builder()
                .symbol(TEST_SYMBOL)
                .type(Types.SecType.STK)
                .price(150.0)
                .position(10.0)
                .build();
        altStockInfo = StockInfo.builder()
                .symbol(TEST_ALT_SYMBOL)
                .type(Types.SecType.STK)
                .price(100.0)
                .position(0.0)
                .build();
                
        portfolio.addStock(testStockInfo);
        portfolio.addStock(altStockInfo);
        
        // Setup mocks
        when(portfolioManager.getPortfolio()).thenReturn(portfolio);
        when(portfolioManager.getIbWrapper()).thenReturn(ibWrapper);

        // Create strategy instance
        portfolio.setMinimumOrder(1000.0);
        portfolio.setLookbackDays(365);
        strategy = new LinearRegressionStrategy(portfolioManager, historyManager, 1);
    }

    public void testLevelManagement() {
        // Add levels and verify they are properly stored
        Assert.assertFalse(strategy.getLevels().keySet().contains(TEST_SYMBOL));

        strategy.addLevel(TEST_SYMBOL, 0.0, 0.1, 1.0, TEST_ALT_SYMBOL);
        Assert.assertTrue(strategy.getLevels().keySet().contains(TEST_SYMBOL));
        Assert.assertEquals(strategy.getLevels().get(TEST_SYMBOL).size(), 1);

        strategy.addLevel(TEST_SYMBOL, 0.33, 0.5, 1.0, TEST_ALT_SYMBOL);
        strategy.addLevel(TEST_SYMBOL, 0.66, 0.9, 1.0, TEST_ALT_SYMBOL);
        Assert.assertEquals(strategy.getLevels().size(), 1);
        Assert.assertEquals(strategy.getLevels().get(TEST_SYMBOL).size(), 3);

        strategy.removeLevel(TEST_SYMBOL, 0.33);
        Assert.assertEquals(strategy.getLevels().get(TEST_SYMBOL).size(), 2);
        Assert.assertTrue(strategy.getLevels().get(TEST_SYMBOL).containsKey(0.0));
        Assert.assertTrue(strategy.getLevels().get(TEST_SYMBOL).containsKey(0.66));

        // Add a level and then remove it
        strategy.addLevel("GOOGL", 0.5, 0.3, 0.5, TEST_ALT_SYMBOL);
        Assert.assertEquals(strategy.getLevels().size(), 2);
        Assert.assertTrue(strategy.getLevels().keySet().contains("GOOGL"));

        strategy.removeSymbol("GOOGL");
        Assert.assertEquals(strategy.getLevels().size(), 1);
        Assert.assertFalse(strategy.getLevels().keySet().contains("GOOGL"));
    }

    @DataProvider(name = "dateProvider")
    public Object[][] createDateData() {
        return new Object[][] {
            {LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2024, 1, 1, 0, 0), 0},
            {LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2024, 1, 2, 0, 0), 1},
            {LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2023, 1, 1, 0, 0), -365},
            {LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2025, 1, 1, 0, 0), 366},
        };
    }

    @Test(dataProvider = "dateProvider")
    public void testConvertDate(LocalDateTime date, LocalDateTime date2, int expected) {
        Assert.assertEquals(strategy.convertDateToDays(date, date2), expected);
    }

    // create data provider for this
    @DataProvider(name = "findLevelsProvider")
    public Object[][] createFindLevelsData() {
        return new Object[][] {
                {0.009, 999},
                {0.01, 0.01},
                {0.329, 0.01},
                {0.33, 0.33},
                {0.659, 0.33},
                {0.66, 0.66},
                {1.249, 0.66},
                {1.25, 1.25},
        };
    }

    @Test(dataProvider = "findLevelsProvider")
    public void testFindLevels(double target, double expectedDouble) {
        Double expected = expectedDouble;
        double expectedPrice = 100;
        double price = expectedPrice * target;
        sampleLevels1();

        if (expected == 999) expected = null;
        System.out.println("price = " + price + " expectedPrice = " + expectedPrice + " expected = " + expected);
        LevelInfo level = strategy.findLevel(TEST_SYMBOL, price, expectedPrice);
        if (level == null) {
            if (expected != null) {
                Assert.fail("Expected level not found");
            }
        } else {
            Assert.assertEquals(level.triggerPct, expected);
        }
    }

    private void sampleLevels1() {
        strategy.addLevel(TEST_SYMBOL, 0.01, 0.1, 1.0, TEST_ALT_SYMBOL);
        strategy.addLevel(TEST_SYMBOL, 0.33, 0.5, 1.0, TEST_ALT_SYMBOL);
        strategy.addLevel(TEST_SYMBOL, 0.66, 0.75, 1.0, TEST_ALT_SYMBOL);
        strategy.addLevel(TEST_SYMBOL, 1.25, 0.9, 1.0, TEST_ALT_SYMBOL);
    }

    // create data provider for this
    @DataProvider(name = "createOrderProvider")
    public Object[][] createCreateOrderData() {
        return new Object[][] {
                {0.5, 0.51, 100, 100, 100, null, 0, 0},
                {0.5, 0.52, 100, 100, 100, null, 0, 0},
                {0.5, 0.52, 110, 100, 100, null, 0, 0},
                {0.5, 0.52, 111, 100, 100, BUY, 11, UNDEF_DOUBLE}, // cashqty not set on stk
                {0.51, 0.5, 100, 110, 100, null, 0, 0},
                {0.52, 0.5, 100, 110, 100, null, 0, 0},
                {0.52, 0.5, 100, 111, 100, SELL, 11, UNDEF_DOUBLE},
        };
    }   

    @Test(dataProvider = "createOrderProvider")
    public void testCreateOrder(double currentPct, double desiredPct,
                                double desiredPosition, double position,
                                double currentPrice,
                                Types.Action expectedAction, double expectedQuantity, double expectedCashQty)
            throws MissingSymbolException {
        Portfolio p = new Portfolio();
        StockInfo stockInfo = StockInfo.builder()
                .symbol(TEST_SYMBOL)
                .price(currentPrice)
                .position(position)
                .build();
        p.addStock(stockInfo);

        Order order = strategy.createOrder(currentPct, desiredPct, desiredPosition, position,
                currentPrice, stockInfo);

        if (expectedAction == null) {
            Assert.assertNull(order);
        } else {
            System.out.println("order = " + order);
            Assert.assertNotNull(order);
            Assert.assertEquals(order.action(), expectedAction);
            Assert.assertEquals(order.orderType(), OrderType.MKT);
            Assert.assertEquals(order.totalQuantity().longValue(), expectedQuantity, 0.001);
            Assert.assertEquals(order.cashQty(), expectedCashQty, 0.001);
        }
    }

    // create data provider for this, assert that hm is called with the correct parameters
    @DataProvider(name = "fetchHistoricalDataProvider")
    public Object[][] createFetchHistoricalDataData() {
        return new Object[][] {
            {LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2024, 1, 2, 0, 0), 1},
            {LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2024, 1, 3, 0, 0), 2},
            {LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2025, 1, 1, 0, 0), 366},
        };
    }

    @Test(dataProvider = "fetchHistoricalDataProvider")
    public void testFetchHistoricalData(LocalDateTime start, LocalDateTime end, int days) throws NoPriceException, RunnableException, IOException, URISyntaxException {
        strategy.fetchHistoricalData(start, end);

        // assert hm is called with the correct parameters
        verify(historyManager).fetchHistory(start, days);
    }


    private void sampleLevels2() {
        strategy.addLevel(TEST_SYMBOL, 0.01, 0.0, 1.0, TEST_ALT_SYMBOL);
        strategy.addLevel(TEST_SYMBOL, 0.75, 0.5, 1.0, TEST_ALT_SYMBOL);
        strategy.addLevel(TEST_SYMBOL, 1.25, 1.0, 1.0, TEST_ALT_SYMBOL);
    }

    @DataProvider(name = "createTradingPlanProvider")
    public Object[][] createCreateTradingPlanData() {
        return new Object[][] {
                {1, 100, 100, 100, 100, 0, BUY,        100, null,   0},
                {1, 100, 100, 100,   0, 2, BUY,         50, BUY,   50},
                {1, 100, 100, 100, 200, 2, SELL,        50, BUY,  150},
                {1, 100, 200, 200,  50, 0, null,         0, null,   0},
                {1, 100, 200, 200,   0, 2, BUY,         25, BUY,   50},
                {1, 100, 200, 200, 200, 2, SELL,        75, BUY,  250},
                {1,  50, 100,  74,   0, 0, null,   5000/74, null,   0},
                {1,  50, 100,  75,   0, 2, BUY,    5000/75, BUY,   50},
                {1,  50, 100, 124,   0, 2, BUY,   5000/124, BUY,   50},
                {1,  50, 100, 125,   0, 1, BUY,  10000/125, null,   0},
        };
    }

    @Test(dataProvider = "createTradingPlanProvider")
    public void testCreateTradingPlan(int days, double price1, double price2, double price3, double pos,
                                      int expectedCount, 
                                      Types.Action expectedAction, int expectedQuantity,
                                      Types.Action expectedAction2, int expectedQuantity2)
            throws Exception {
        sampleLevels2();
        altStockInfo.setPrice(100);
        altStockInfo.setPosition(0);

        LinearRegressionHistoryManager linRegMrg = new LinearRegressionHistoryManager(portfolioManager);
        testStockInfo.setPrice(price1);

        LocalDateTime date = LocalDateTime.of(2024, 1, 1, 0, 0);
        linRegMrg.simulateDay(portfolio, null, date.minusDays(days));

        testStockInfo.setPrice(price2);
        linRegMrg.simulateDay(portfolio, null, date);

        portfolio.getRunState().setProcessingDateTime(date);
        testStockInfo.setPrice(price3);
        testStockInfo.setPosition(pos);

        portfolio.updateTotalMarketValue();
        System.out.println("Market Value = " + portfolio.getTotalMarketValue());

        Plan plan = strategy.createTradingPlan(linRegMrg.getRegressions());

        Assert.assertEquals(plan.getOrders().size(), expectedCount);
        if (expectedCount > 0) {
            Order order0 = plan.getOrders().get(0).order;
            System.out.println("order0.action() = " + order0.action() + " " + expectedAction);
            System.out.println("order0.totalQuantity() = " + order0.totalQuantity() + " " + expectedQuantity);
            System.out.println("value = " + (order0.totalQuantity().longValue() * price3));
            Assert.assertEquals(order0.action(), expectedAction);
            Assert.assertEquals(order0.totalQuantity().longValue(), expectedQuantity);

            if (expectedCount > 1) {
                Order order1 = plan.getOrders().get(1).order;
                System.out.println("order1.action() = " + order1.action() + " " + expectedAction2);
                System.out.println("order1.totalQuantity() = " + order1.totalQuantity() + " " + expectedQuantity2);
                System.out.println("value = " + (order1.totalQuantity().longValue() * 100.0));
                Assert.assertEquals(order1.action(), expectedAction2);
                Assert.assertEquals(order1.totalQuantity().longValue(), expectedQuantity2);
            }
        }
    }

} 