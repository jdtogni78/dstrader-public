package com.dotstar.dstrader.standalone.report;

import com.dotstar.dstrader.portfolio.report.StockAllocationData;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Unit tests for StockAllocationData.
 * Critical for financial accuracy - tests boundary conditions carefully.
 */
public class TestStockAllocationData {

    @Test
    public void testBasicBuilder() {
        StockAllocationData data = StockAllocationData.builder()
                .symbol("SOXL")
                .currentShare(0.15)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .marketValue(1500.0)
                .price(25.0)
                .position(60.0)
                .needsRebalance(true)
                .build();

        assertEquals(data.getSymbol(), "SOXL");
        assertEquals(data.getCurrentShare(), 0.15, 0.0001);
        assertEquals(data.getTargetShare(), 0.10, 0.0001);
        assertEquals(data.getMinShare(), 0.08, 0.0001);
        assertEquals(data.getMaxShare(), 0.12, 0.0001);
        assertEquals(data.getMarketValue(), 1500.0, 0.01);
        assertEquals(data.getPrice(), 25.0, 0.01);
        assertEquals(data.getPosition(), 60.0, 0.01);
        assertTrue(data.isNeedsRebalance());
    }

    @DataProvider(name = "bandTestCases")
    public Object[][] bandTestCases() {
        return new Object[][] {
                // currentShare, minShare, maxShare, expectedBelowMin, expectedAboveMax, expectedWithinBand
                { 0.10, 0.08, 0.12, false, false, true },   // Within band (at target)
                { 0.08, 0.08, 0.12, false, false, true },   // At lower boundary (inclusive)
                { 0.12, 0.08, 0.12, false, false, true },   // At upper boundary (inclusive)
                { 0.07, 0.08, 0.12, true, false, false },   // Below min
                { 0.13, 0.08, 0.12, false, true, false },   // Above max
                { 0.079, 0.08, 0.12, true, false, false },  // Just below min
                { 0.121, 0.08, 0.12, false, true, false },  // Just above max
                { 0.0, 0.08, 0.12, true, false, false },    // Zero allocation
                { 0.50, 0.08, 0.12, false, true, false },   // Way above max
        };
    }

    @Test(dataProvider = "bandTestCases")
    public void testBandBoundaries(double currentShare, double minShare, double maxShare,
                                   boolean expectedBelowMin, boolean expectedAboveMax,
                                   boolean expectedWithinBand) {
        StockAllocationData data = StockAllocationData.builder()
                .symbol("TEST")
                .currentShare(currentShare)
                .targetShare((minShare + maxShare) / 2.0)
                .minShare(minShare)
                .maxShare(maxShare)
                .build();

        assertEquals(data.isBelowMin(), expectedBelowMin,
                "isBelowMin failed for currentShare=" + currentShare);
        assertEquals(data.isAboveMax(), expectedAboveMax,
                "isAboveMax failed for currentShare=" + currentShare);
        assertEquals(data.isWithinBand(), expectedWithinBand,
                "isWithinBand failed for currentShare=" + currentShare);
    }

    @Test
    public void testDeviationFromTarget() {
        StockAllocationData overAllocated = StockAllocationData.builder()
                .symbol("OVER")
                .currentShare(0.15)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .build();
        assertEquals(overAllocated.getDeviationFromTarget(), 0.05, 0.0001);

        StockAllocationData underAllocated = StockAllocationData.builder()
                .symbol("UNDER")
                .currentShare(0.05)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .build();
        assertEquals(underAllocated.getDeviationFromTarget(), -0.05, 0.0001);

        StockAllocationData atTarget = StockAllocationData.builder()
                .symbol("TARGET")
                .currentShare(0.10)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .build();
        assertEquals(atTarget.getDeviationFromTarget(), 0.0, 0.0001);
    }

    @Test
    public void testBandWidth() {
        StockAllocationData data = StockAllocationData.builder()
                .symbol("TEST")
                .currentShare(0.10)
                .targetShare(0.10)
                .minShare(0.08)  // 2% below target
                .maxShare(0.12)  // 2% above target
                .build();

        assertEquals(data.getBandWidth(), 0.02, 0.0001);
    }

    @Test
    public void testNarrowBand() {
        // Test with very narrow band (tight tolerance)
        StockAllocationData data = StockAllocationData.builder()
                .symbol("TIGHT")
                .currentShare(0.1001)
                .targetShare(0.10)
                .minShare(0.099)
                .maxShare(0.101)
                .build();

        assertTrue(data.isWithinBand());
        assertEquals(data.getBandWidth(), 0.001, 0.00001);
    }

    @Test
    public void testWideBand() {
        // Test with wide band (loose tolerance)
        StockAllocationData data = StockAllocationData.builder()
                .symbol("LOOSE")
                .currentShare(0.25)
                .targetShare(0.20)
                .minShare(0.10)
                .maxShare(0.30)
                .build();

        assertTrue(data.isWithinBand());
        assertEquals(data.getBandWidth(), 0.10, 0.0001);
    }

    @Test
    public void testSymmetricBand() {
        // Verify band is symmetric around target
        double target = 0.15;
        double deviation = 0.03;

        StockAllocationData data = StockAllocationData.builder()
                .symbol("SYM")
                .currentShare(target)
                .targetShare(target)
                .minShare(target - deviation)
                .maxShare(target + deviation)
                .build();

        assertEquals(data.getMinShare(), target - deviation, 0.0001);
        assertEquals(data.getMaxShare(), target + deviation, 0.0001);
        assertEquals(data.getBandWidth(), deviation, 0.0001);
    }

    @Test
    public void testMarketValueCalculation() {
        // position * price should equal marketValue
        double price = 45.50;
        double position = 100.0;
        double expectedMarketValue = price * position;

        StockAllocationData data = StockAllocationData.builder()
                .symbol("MKT")
                .currentShare(0.10)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .price(price)
                .position(position)
                .marketValue(expectedMarketValue)
                .build();

        assertEquals(data.getMarketValue(), expectedMarketValue, 0.01);
        assertEquals(data.getPrice() * data.getPosition(), data.getMarketValue(), 0.01);
    }
}
