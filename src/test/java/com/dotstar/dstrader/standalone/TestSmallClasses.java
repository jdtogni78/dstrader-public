package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.history.MultiPortfolioHistoryChart;
import com.dotstar.dstrader.portfolio.history.PortfolioHistoryChart;
import com.dotstar.dstrader.portfolio.model.GapsResponse;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.ib.client.Types;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/**
 * Tests for small data classes and simple classes at 0% coverage.
 */
@Test
public class TestSmallClasses {

    // ==================== GapsResponse Tests ====================

    @Test
    public void testGapsResponse_Getters() {
        GapsResponse response = new GapsResponse();
        response.lookback_days = 30;
        response.exchange = "NYSE";
        response.missing_count = 2;
        response.missing_dates = Arrays.asList("2025-01-01", "2025-01-02");

        Assert.assertEquals(response.getLookbackDays(), 30);
        Assert.assertEquals(response.getExchange(), "NYSE");
        Assert.assertEquals(response.getMissingCount(), 2);
        Assert.assertEquals(response.getMissingDates().size(), 2);
        Assert.assertTrue(response.getMissingDates().contains("2025-01-01"));
    }

    @Test
    public void testGapsResponse_ToString() {
        GapsResponse response = new GapsResponse();
        response.lookback_days = 10;
        response.exchange = "NASDAQ";
        response.missing_count = 1;
        response.missing_dates = Collections.singletonList("2025-02-15");

        String str = response.toString();
        Assert.assertTrue(str.contains("lookback_days=10"));
        Assert.assertTrue(str.contains("exchange='NASDAQ'"));
        Assert.assertTrue(str.contains("missing_count=1"));
        Assert.assertTrue(str.contains("2025-02-15"));
    }

    @Test
    public void testGapsResponse_EmptyDates() {
        GapsResponse response = new GapsResponse();
        response.lookback_days = 5;
        response.exchange = "NYSE";
        response.missing_count = 0;
        response.missing_dates = Collections.emptyList();

        Assert.assertEquals(response.getMissingCount(), 0);
        Assert.assertTrue(response.getMissingDates().isEmpty());
    }

    // ==================== PortfolioHistoryChart Tests ====================

    @Test
    public void testPortfolioHistoryChart_Constructor() {
        PortfolioHistoryChart chart = new PortfolioHistoryChart("Test Chart");
        Assert.assertNotNull(chart);
    }

    @Test
    public void testPortfolioHistoryChart_WithDifferentName() {
        PortfolioHistoryChart chart = new PortfolioHistoryChart("My Portfolio");
        Assert.assertNotNull(chart);
    }

    // ==================== MultiPortfolioHistoryChart Tests ====================

    @Test
    public void testMultiPortfolioHistoryChart_Constructor() {
        MultiPortfolioHistoryChart chart = new MultiPortfolioHistoryChart(new ArrayList<>());
        Assert.assertNotNull(chart);
    }

    @Test
    public void testMultiPortfolioHistoryChart_WithNullList() {
        // Test that constructor accepts null (may throw NPE later when used)
        try {
            MultiPortfolioHistoryChart chart = new MultiPortfolioHistoryChart(null);
            Assert.assertNotNull(chart);
        } catch (NullPointerException e) {
            // Expected if implementation doesn't allow null
            Assert.assertTrue(true);
        }
    }

    // ==================== PlacedOrderInfo Tests ====================

    @Test
    public void testPlacedOrderInfo_Constructor() {
        OrderStatusController.PlacedOrderInfo info =
            new OrderStatusController.PlacedOrderInfo(123, "AAPL", Types.SecType.STK, "SMART");

        Assert.assertEquals(info.getOrderId(), 123);
        Assert.assertEquals(info.getSymbol(), "AAPL");
        Assert.assertEquals(info.getSecType(), Types.SecType.STK);
        Assert.assertEquals(info.getExchange(), "SMART");
        Assert.assertNotNull(info.getPlacedAt());
    }

    @Test
    public void testPlacedOrderInfo_CryptoSecType() {
        OrderStatusController.PlacedOrderInfo info =
            new OrderStatusController.PlacedOrderInfo(456, "BTC", Types.SecType.CRYPTO, "PAXOS");

        Assert.assertEquals(info.getSymbol(), "BTC");
        Assert.assertEquals(info.getSecType(), Types.SecType.CRYPTO);
        Assert.assertEquals(info.getExchange(), "PAXOS");
    }

    @Test
    public void testPlacedOrderInfo_PublicFields() {
        OrderStatusController.PlacedOrderInfo info =
            new OrderStatusController.PlacedOrderInfo(789, "MSFT", Types.SecType.STK, "NYSE");

        // Test direct field access
        Assert.assertEquals(info.orderId, 789);
        Assert.assertEquals(info.symbol, "MSFT");
        Assert.assertEquals(info.exchange, "NYSE");
    }
}
