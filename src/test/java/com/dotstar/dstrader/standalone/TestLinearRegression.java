package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.LinearRegression;
import com.dotstar.dstrader.portfolio.PriceUpdateManager;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.ib.client.Bar;
import com.ib.client.Decimal;
import com.ib.client.EClient;
import lombok.SneakyThrows;
import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.mockito.MockitoAnnotations;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.LinearRegressionHistoryManager;
import com.ib.client.Types;
import org.mockito.Mockito;
import static org.mockito.Mockito.*;
import java.io.File;

import java.time.LocalDateTime;
import java.util.HashMap;

import static org.testng.AssertJUnit.*;


@Test
public class TestLinearRegression {

    public void testFuturePrice() {
        double slope = 2.0;
        double intercept = 10.0;
        double time = 5.0;
        
        double expectedPrice = 20.0; // 2.0 * 5.0 + 10.0
        double actualPrice = LinearRegression.futurePrice(slope, intercept, time);
        
        assertEquals(expectedPrice, actualPrice, 0.001);
    }
    
    public void testCalculateOptionPrice() {
        double fee = 5.0;
        double contractPrice = 10.0;
        double contractQty = 1.0;
        double strikePrice = 100.0;

        // The method uses futurePrice(0.5, 0.5, currentTimeMillis)
        // which equals 0.5 * currentTime + 0.5
        double expectedApprox = 0.5 * System.currentTimeMillis() + 0.5;

        double result = LinearRegression.calculateOptionPrice(fee, contractPrice, contractQty, strikePrice);
        // Use 1E9 tolerance to account for slight time difference
        assertEquals(expectedApprox, result, 1E9);
        assertTrue(result > 0);
    }
    
    public void testCalculate() throws Exception {
        LinearRegression regression = new LinearRegression();

        Portfolio portfolio = createPortfolio();
        StockInfo stock = portfolio.getStocks().get(0);
        LocalDateTime startDate = LocalDateTime.of(2023, 2, 1, 0, 0);
        LocalDateTime endDate = startDate.plusDays(1);

        setPriceCache(stock, startDate, endDate);

        HashMap<StockInfo, SimpleRegression> results = regression.calculate(portfolio, startDate, endDate.plusDays(1));

        assertNotNull(results);
        assertFalse(results.isEmpty());
        assertTrue(results.containsKey(stock));

        validateLR(results, -1938800.0, 100.0);
    }

    @SneakyThrows
    private Portfolio createPortfolio() {
        Portfolio portfolio = new Portfolio();
        portfolio.setName("Test Portfolio");
        StockInfo stock = StockInfo.builder()
                .symbol("AAPL")
                .position(1)
                .type(Types.SecType.STK)
                .build();
        portfolio.addStock(stock);
        return portfolio;
    }

    private static void setPriceCache(StockInfo stock, LocalDateTime startDate, LocalDateTime endDate) {
        PriceCache cache = PriceCache.mainCache();
        cache.clear();
        cache.put(stock.getSymbol(), startDate, new Bar(stock.getSymbol(), 100.0, 100.0, 100.0, 100.0, Decimal.get(100.0), 0, Decimal.get(100.0)));
        cache.put(stock.getSymbol(), endDate, new Bar(stock.getSymbol(), 200.0, 200.0, 200.0, 200.0,
                Decimal.get(200.0), 0, Decimal.get(200.0)));
    }

    private static void validateLR(HashMap<StockInfo, SimpleRegression> results, double intercept, double slope) {
        SimpleRegression reg = results.values().stream().findFirst().get();
        System.out.println("Slope " + reg.getSlope() + " Intercept " + reg.getIntercept());
        assertEquals(intercept, reg.getIntercept());
        assertEquals(slope, reg.getSlope());
    }

    @Test
    public void testLinearRegression() throws Exception {

        MockitoAnnotations.openMocks(this);
        OrderStatusController mockOSC = mock(OrderStatusController.class);
        IBWrapper mockIBWrapper = mock(IBWrapper.class);
        EClient client = mock(EClient.class);
        when(mockIBWrapper.mainClient()).thenReturn(client);
        when(mockIBWrapper.getOrderStatusController()).thenReturn(mockOSC);

        Portfolio portfolio = createPortfolio();
        PortfolioManager pm = mock(PortfolioManager.class);
        when(pm.getIbWrapper()).thenReturn(mockIBWrapper);
//        when(pm.getStrategy()).thenCallRealMethod();
        when(pm.getPortfolio()).thenReturn(portfolio);
//        PriceUpdateManager mockPUM = mock(PriceUpdateManager.class);
//        when(pm.getPriceUpdateManager()).thenReturn(mockPUM);
        // Setup
        LocalDateTime startDate = LocalDateTime.of(2023, 2, 1, 0, 0);
        LocalDateTime endDate = startDate.plusDays(2);
        StockInfo stock = portfolio.getStocks().get(0);

        setPriceCache(stock, startDate, startDate.plusDays(1));

        LinearRegression regression = new LinearRegression();
        LinearRegressionHistoryManager lrhm = regression.linearRegression(pm, startDate, endDate);
        
        // Verify
        assertNotNull(lrhm);
        verify(pm).setHistoryManager(any(LinearRegressionHistoryManager.class));
        HashMap<StockInfo, SimpleRegression> regs = lrhm.getRegressions();
        validateLR(regs, -1938800.0, 100.0);
    }
    
    @Test
    public void testCreateChart() throws Exception {
        // Setup
        Portfolio portfolio = createPortfolio();
        StockInfo stock = portfolio.getStocks().get(0);

        LocalDateTime startDate = LocalDateTime.of(2023, 2, 1, 0, 0);
        LocalDateTime endDate = startDate.plusDays(1);
        
        // Setup price cache
        setPriceCache(stock, startDate, endDate);

        LinearRegression regression = new LinearRegression();
        regression.createChart(portfolio, "AAPL", Types.SecType.STK, startDate, endDate);
        
        // Verify chart file was created
        File chartFile = new File("out/AAPL_before.png");
        assertTrue("Chart file should exist", chartFile.exists());
        
        // Cleanup
        chartFile.delete();
    }
}
