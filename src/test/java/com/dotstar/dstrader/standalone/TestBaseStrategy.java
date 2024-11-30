package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.PriceUpdateManager;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.orders.*;

import com.ib.client.EClient;
import lombok.SneakyThrows;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import static org.mockito.Mockito.*;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.testng.annotations.BeforeMethod;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.ib.client.Types.Action;

@Test
public class TestBaseStrategy {

    @Mock private IBWrapper mockIBWrapper;
    @Mock private OrderExecutor mockExecutor;
    @Mock private OrderStatusController mockOSC;
    @Mock private PortfolioManager pm;
    private Portfolio portfolio;

    @BeforeMethod
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        mockOSC = mock(OrderStatusController.class);
        portfolio = new Portfolio();
        mockIBWrapper = mock(IBWrapper.class);
        EClient client = mock(EClient.class);
        when(mockIBWrapper.mainClient()).thenReturn(client);
        pm = mock(PortfolioManager.class);
        when(pm.getStrategy()).thenCallRealMethod();
        when(pm.getPortfolio()).thenReturn(portfolio);
        when(pm.getIbWrapper()).thenReturn(mockIBWrapper);
        PriceUpdateManager mockPUM = mock(PriceUpdateManager.class);
        when(pm.getPriceUpdateManager()).thenReturn(mockPUM);
        when(mockIBWrapper.getOrderStatusController()).thenReturn(mockOSC);
    }

    public void testDefaultStrategy() {
        PortfolioManager portfolioManager = new PortfolioManager(mockIBWrapper, portfolio);
        BaseStrategy strategy = portfolioManager.getStrategy();
        Assert.assertTrue(strategy instanceof SimpleRebalanceStrategy);

        portfolio.setStrategyName(EasyQuitterStrategy.NAME);
        portfolioManager = new PortfolioManager(mockIBWrapper, portfolio);
        Assert.assertTrue(portfolioManager.getStrategy() instanceof EasyQuitterStrategy);
    }

    @DataProvider(name="needsUpdate")
    public Object[][] dpNeedsUpdate() {
        return new Object[][]{
                //symb, mktval, tgt%, devi,  total, rebal, days, isDue, needs
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,    0, false, false, "Days since rebalance: 0\n\n"},
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,   -1,  true, true,  "Needed update\nWas due by date\nDays since rebalance: 0\n\n"},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,     0, false, true,  "Needed update\nNeeded rebalance: " +
                        "SOXL\nDays since rebalance: 0\n\n"},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,    -1,  true, true,  "Needed update\n" +
                        "Needed rebalance: SOXL\nWas due by date\nDays since rebalance: 0\n\n"},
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
        p.addStock(si);
        p.updateTotalMarketValue();

        RunState runState = p.getRunState();
        runState.setRebalancePeriod(10);
        runState.setLastRebalance(dt);
        runState.setProcessingDateTime(today);
        runState.calculateNextUpdate();

        Assert.assertEquals(si.getMarketValue(), marketValue);
        Assert.assertEquals(runState.isDueByDate(), isDue);
        Assert.assertEquals(si.needsRebalance(), rebalance);

        SimpleRebalanceStrategy strat = new SimpleRebalanceStrategy(new IBWrapper(), p);
        strat.shouldRun();
        strat.isDueByDate();
        Assert.assertEquals(p.getReasons(), reasons);
        Assert.assertEquals(p.neededUpdate(), expected);
    }

    @DataProvider(name="strategyTypes")
    public Object[][] dpStrategyTypes() {
        return new Object[][] {
            {EasyQuitterStrategy.NAME, EasyQuitterStrategy.class},
            {LinearRegressionStrategy.NAME, LinearRegressionStrategy.class},
            {null, SimpleRebalanceStrategyEx.class},  // default case
            {"unknown", SimpleRebalanceStrategyEx.class}  // fallback case
        };
    }

    @Test(dataProvider = "strategyTypes")
    public void testGetStrategy(String strategyName, Class<?> expectedClass) {
        portfolio.setStrategyName(strategyName);
        BaseStrategy strategy = BaseStrategy.getStrategy(pm, mockIBWrapper, portfolio);
        
        Assert.assertTrue(expectedClass.isInstance(strategy), 
            "Expected strategy of type " + expectedClass.getSimpleName() + 
            " but got " + strategy.getClass().getSimpleName());
        strategy.clearFiles();
    }

    @SneakyThrows
    @Test
    public void testBasicStrategyBehavior() {
        BaseStrategy strategy = new BaseStrategy() {
            @Override
            public Plan createTradingPlan(boolean dueByDate) throws Exception {
                return null;
            }
        };
        
        // Test default behaviors
        Assert.assertTrue(strategy.shouldRun(), "Default shouldRun should return true");
        Assert.assertEquals(strategy.getOrdersPlacedCount(), 0, "Initial orders count should be 0");
        Assert.assertTrue(strategy.isAllowSellOnly(), "Default allowSellOnly should be true");
        
        // Test setter
        strategy.setAllowSellOnly(false);
        Assert.assertFalse(strategy.isAllowSellOnly(), "allowSellOnly should be false after setting");
    }

    @Test
    public void testRunStrategy() throws Exception {
        // Setup
        RunState runState = new RunState();
        runState.setProcessingDateTime(LocalDateTime.of(2024, 11, 26, 10, 0));
        portfolio.setRunState(runState);
        
        // Create test strategy
        TestStrategy strategy = new TestStrategy(portfolio);
        strategy.setExecutor(mockExecutor);
        
        // Create test plan
        Plan testPlan = new Plan();
        StockOrder testOrder = TestUtils.createStockMarketOrder(pm, "TEST", 100.0, 10.0);
        testOrder.order = new com.ib.client.Order();
        testOrder.order.action(Action.BUY);
        testOrder.stockInfo = StockInfo.builder()
                .symbol("TEST")
                .portfolio(portfolio)
                .build();
        testPlan.addOrder(testOrder);
        strategy.setTestPlan(testPlan);

        // Setup mocks
        doNothing().when(mockExecutor).setOrderIds(any(Plan.class));
        doNothing().when(mockExecutor).resetOrderStatus();
        doNothing().when(mockExecutor).canPlaceOrder(any(StockOrder.class));
        doNothing().when(mockExecutor).placeOrder(any(StockOrder.class), anyDouble());

        // Execute
        Plan resultPlan = strategy.runStrategy();

        // Verify
        verify(mockExecutor).setOrderIds(testPlan);
        verify(mockExecutor).resetOrderStatus();
        verify(mockExecutor).canPlaceOrder(any(StockOrder.class));
        verify(mockExecutor).placeOrder(any(StockOrder.class), anyDouble());
        
        Assert.assertEquals(strategy.getOrdersPlacedCount(), 1);
        Assert.assertEquals(runState.getPhase(), RunState.Phase.PLAN_EXECUTED);
        Assert.assertSame(resultPlan, testPlan);
    }

    @Test
    public void testRunStrategyWithEmptyPlan() throws Exception {
        // Setup
        RunState runState = new RunState();
        runState.setProcessingDateTime(LocalDateTime.of(2024, 11, 27, 10, 0));
        portfolio.setRunState(runState);
        
        TestStrategy strategy = new TestStrategy(portfolio);
        strategy.setExecutor(mockExecutor);
        
        // Create empty plan
        Plan emptyPlan = new Plan();
        strategy.setTestPlan(emptyPlan);

        // Execute
        Plan resultPlan = strategy.runStrategy();

        // Verify
        verify(mockExecutor).setOrderIds(emptyPlan);
        verify(mockExecutor).resetOrderStatus();
        verify(mockExecutor, never()).canPlaceOrder(any(StockOrder.class));
        verify(mockExecutor, never()).placeOrder(any(StockOrder.class), anyDouble());
        
        Assert.assertEquals(strategy.getOrdersPlacedCount(), 0);
        Assert.assertEquals(runState.getPhase(), RunState.Phase.PLAN_SKIPPED);
        Assert.assertSame(resultPlan, emptyPlan);
    }

    // Helper test strategy class
    private static class TestStrategy extends BaseStrategy {
        private Plan testPlan;

        public TestStrategy(Portfolio portfolio) {
            this.portfolio = portfolio;
            this.executor = new SimulatedOrderExecutor(portfolio, null, null, null);
        }

        public void setTestPlan(Plan plan) {
            this.testPlan = plan;
        }

        @Override
        public Plan createTradingPlan(boolean dueByDate) {
            this.plan = testPlan;
            return testPlan;
        }
    }

}
