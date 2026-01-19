package com.dotstar.dstrader.standalone.report;

import com.dotstar.dstrader.portfolio.report.ReportDataCollector;
import com.dotstar.dstrader.portfolio.report.StockAllocationData;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Unit tests for ReportDataCollector.
 * Tests the standalone methods without requiring a full Portfolio.
 */
public class TestReportDataCollector {

    private ReportDataCollector collector;

    @BeforeMethod
    public void setUp() {
        collector = new ReportDataCollector();
    }

    @Test
    public void testInitialState() {
        assertNotNull(collector.getProcessingTime());
        assertFalse(collector.hasErrors());
        assertFalse(collector.hasWarnings());
        assertEquals(collector.getErrorCount(), 0);
        assertEquals(collector.getWarningCount(), 0);
        assertTrue(collector.getStockAllocations().isEmpty());
        assertTrue(collector.getPlannedOrders().isEmpty());
    }

    @Test
    public void testAddError() {
        collector.addError("Test error 1");
        collector.addError("Test error 2");

        assertTrue(collector.hasErrors());
        assertEquals(collector.getErrorCount(), 2);
        assertEquals(collector.getErrors().get(0), "Test error 1");
        assertEquals(collector.getErrors().get(1), "Test error 2");
    }

    @Test
    public void testAddWarning() {
        collector.addWarning("Test warning");

        assertTrue(collector.hasWarnings());
        assertEquals(collector.getWarningCount(), 1);
        assertEquals(collector.getWarnings().get(0), "Test warning");
    }

    @Test
    public void testAddInfo() {
        collector.addInfo("Info message");

        assertEquals(collector.getInfoMessages().size(), 1);
        assertEquals(collector.getInfoMessages().get(0), "Info message");
    }

    @Test
    public void testStatusSummary_Failed() {
        collector.addError("Critical error");

        assertEquals(collector.getStatusSummary(), "FAILED");
    }

    @Test
    public void testStatusSummary_Warning() {
        collector.addWarning("Minor warning");

        assertEquals(collector.getStatusSummary(), "WARNING");
    }

    @Test
    public void testStatusSummary_OK() {
        // No errors, no warnings, no update needed
        assertEquals(collector.getStatusSummary(), "OK");
    }

    @Test
    public void testClear() {
        collector.addError("Error");
        collector.addWarning("Warning");
        collector.addInfo("Info");
        collector.addReason("Reason");

        collector.clear();

        assertFalse(collector.hasErrors());
        assertFalse(collector.hasWarnings());
        assertTrue(collector.getInfoMessages().isEmpty());
        assertTrue(collector.getReasons().isEmpty());
    }

    @Test
    public void testErrorsListIsImmutable() {
        collector.addError("Error");

        try {
            collector.getErrors().add("Should fail");
            fail("Should have thrown UnsupportedOperationException");
        } catch (UnsupportedOperationException e) {
            // Expected
        }
    }

    @Test
    public void testWarningsListIsImmutable() {
        collector.addWarning("Warning");

        try {
            collector.getWarnings().add("Should fail");
            fail("Should have thrown UnsupportedOperationException");
        } catch (UnsupportedOperationException e) {
            // Expected
        }
    }

    @Test
    public void testGetStocksNeedingRebalance() {
        // Manually add allocations to test filtering
        // This would normally come from collectFromPortfolio
        collector.getStockAllocations().add(StockAllocationData.builder()
                .symbol("SOXL")
                .currentShare(0.15)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .needsRebalance(true)
                .build());

        collector.getStockAllocations().add(StockAllocationData.builder()
                .symbol("SPXL")
                .currentShare(0.10)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .needsRebalance(false)
                .build());

        var needsRebalance = collector.getStocksNeedingRebalance();
        assertEquals(needsRebalance.size(), 1);
        assertEquals(needsRebalance.get(0).getSymbol(), "SOXL");
    }

    @Test
    public void testGetStocksOutOfBand() {
        collector.getStockAllocations().add(StockAllocationData.builder()
                .symbol("ABOVE")
                .currentShare(0.15)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .build());

        collector.getStockAllocations().add(StockAllocationData.builder()
                .symbol("BELOW")
                .currentShare(0.05)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .build());

        collector.getStockAllocations().add(StockAllocationData.builder()
                .symbol("WITHIN")
                .currentShare(0.10)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .build());

        var outOfBand = collector.getStocksOutOfBand();
        assertEquals(outOfBand.size(), 2);
        assertTrue(outOfBand.stream().anyMatch(s -> s.getSymbol().equals("ABOVE")));
        assertTrue(outOfBand.stream().anyMatch(s -> s.getSymbol().equals("BELOW")));
        assertFalse(outOfBand.stream().anyMatch(s -> s.getSymbol().equals("WITHIN")));
    }

    @Test
    public void testSetLogFilePath() {
        collector.setLogFilePath("/logs/test.log");
        assertEquals(collector.getLogFilePath(), "/logs/test.log");
    }

    @Test
    public void testGetDisplayName_WithNickname() {
        collector.setNickName("FamilyFund1");
        collector.setAccountName("U0000005");
        assertEquals(collector.getDisplayName(), "FamilyFund1");
    }

    @Test
    public void testGetDisplayName_NicknameNull_FallsBackToAccountName() {
        collector.setNickName(null);
        collector.setAccountName("U0000005");
        assertEquals(collector.getDisplayName(), "U0000005");
    }

    @Test
    public void testGetDisplayName_NicknameBlank_FallsBackToAccountName() {
        collector.setNickName("   ");
        collector.setAccountName("U0000005");
        assertEquals(collector.getDisplayName(), "U0000005");
    }

    @Test
    public void testGetDisplayName_BothNull_ReturnsUnknown() {
        collector.setNickName(null);
        collector.setAccountName(null);
        assertEquals(collector.getDisplayName(), "Unknown");
    }
}
