package com.dotstar.dstrader.standalone.report;

import com.dotstar.dstrader.portfolio.report.OrderData;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Unit tests for OrderData.
 */
public class TestOrderData {

    @Test
    public void testBuyOrder() {
        OrderData order = OrderData.builder()
                .symbol("SOXL")
                .action("BUY")
                .orderType("MKT")
                .quantity(10.0)
                .estimatedPrice(25.0)
                .estimatedCost(250.0)
                .status("PLANNED")
                .build();

        assertTrue(order.isBuy());
        assertFalse(order.isSell());
        assertEquals(order.getSignedCost(), -250.0, 0.01);
    }

    @Test
    public void testSellOrder() {
        OrderData order = OrderData.builder()
                .symbol("SPXL")
                .action("SELL")
                .orderType("MKT")
                .quantity(5.0)
                .estimatedPrice(100.0)
                .estimatedCost(500.0)
                .status("EXECUTED")
                .build();

        assertFalse(order.isBuy());
        assertTrue(order.isSell());
        assertTrue(order.isExecuted());
        assertEquals(order.getSignedCost(), 500.0, 0.01);
    }

    @Test
    public void testOrderStatus() {
        OrderData planned = OrderData.builder()
                .symbol("TEST")
                .action("BUY")
                .status("PLANNED")
                .build();
        assertFalse(planned.isExecuted());
        assertFalse(planned.isFailed());

        OrderData executed = OrderData.builder()
                .symbol("TEST")
                .action("BUY")
                .status("EXECUTED")
                .build();
        assertTrue(executed.isExecuted());
        assertFalse(executed.isFailed());

        OrderData failed = OrderData.builder()
                .symbol("TEST")
                .action("BUY")
                .status("FAILED")
                .build();
        assertFalse(failed.isExecuted());
        assertTrue(failed.isFailed());
    }

    @Test
    public void testCaseInsensitiveActions() {
        OrderData buy1 = OrderData.builder().action("buy").build();
        OrderData buy2 = OrderData.builder().action("BUY").build();
        OrderData buy3 = OrderData.builder().action("Buy").build();

        assertTrue(buy1.isBuy());
        assertTrue(buy2.isBuy());
        assertTrue(buy3.isBuy());

        OrderData sell1 = OrderData.builder().action("sell").build();
        OrderData sell2 = OrderData.builder().action("SELL").build();

        assertTrue(sell1.isSell());
        assertTrue(sell2.isSell());
    }
}
