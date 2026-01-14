package com.dotstar.dstrader.standalone.report;

import com.dotstar.dstrader.portfolio.report.HtmlEmailBuilder;
import com.dotstar.dstrader.portfolio.report.OrderData;
import com.dotstar.dstrader.portfolio.report.ReportDataCollector;
import com.dotstar.dstrader.portfolio.report.StockAllocationData;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Tests for HtmlEmailBuilder.
 * Verifies HTML generation produces valid, well-structured output.
 */
public class TestHtmlEmailBuilder {

    private HtmlEmailBuilder builder;
    private ReportDataCollector reportData;

    @BeforeMethod
    public void setUp() {
        builder = new HtmlEmailBuilder();
        reportData = createTestReportData();
    }

    @Test
    public void testBuildDailyRunReport_BasicStructure() {
        String html = builder.buildDailyRunReport(reportData);

        assertNotNull(html);
        assertTrue(html.contains("<!DOCTYPE html>"));
        assertTrue(html.contains("<html>"));
        assertTrue(html.contains("</html>"));
        assertTrue(html.contains("<body>"));
        assertTrue(html.contains("</body>"));
    }

    @Test
    public void testBuildDailyRunReport_ContainsHeader() {
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("DSTrader Daily Report"));
        assertTrue(html.contains("TestPortfolio"));
        assertTrue(html.contains("TEST123"));
    }

    @Test
    public void testBuildDailyRunReport_ContainsAllocations() {
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("SOXL"));
        assertTrue(html.contains("SPXL"));
        assertTrue(html.contains("Current Allocations"));
    }

    @Test
    public void testBuildDailyRunReport_ContainsPercentages() {
        String html = builder.buildDailyRunReport(reportData);

        // Should contain percentage values
        assertTrue(html.contains("15") || html.contains("15.0%"));
        assertTrue(html.contains("10") || html.contains("10.0%"));
    }

    @Test
    public void testBuildDailyRunReport_ShowsWarnings() {
        reportData.addWarning("Test warning message");
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("Warnings"));
        assertTrue(html.contains("Test warning message"));
        assertTrue(html.contains("warning-box"));
    }

    @Test
    public void testBuildDailyRunReport_ShowsErrors() {
        reportData.addError("Test error message");
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("Errors"));
        assertTrue(html.contains("Test error message"));
        assertTrue(html.contains("error-box"));
    }

    @Test
    public void testBuildDailyRunReport_NoWarningsWhenEmpty() {
        // Create fresh report data with no warnings
        ReportDataCollector emptyData = new ReportDataCollector();
        String html = builder.buildDailyRunReport(emptyData);

        // Should not contain warning section when no warnings
        assertFalse(html.contains("<h3>Warnings</h3>"));
    }

    @Test
    public void testBuildDailyRunReport_StatusClassOK() {
        String html = builder.buildDailyRunReport(reportData);

        // With no errors/warnings, should have OK status
        assertTrue(html.contains("header-ok") || html.contains("header-success"));
    }

    @Test
    public void testBuildDailyRunReport_StatusClassError() {
        reportData.addError("Critical error");
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("header-error"));
    }

    @Test
    public void testBuildDailyRunReport_StatusClassWarning() {
        reportData.addWarning("Warning message");
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("header-warning"));
    }

    @Test
    public void testBuildDailyRunReport_ContainsCSS() {
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("<style>"));
        assertTrue(html.contains("</style>"));
        assertTrue(html.contains("font-family"));
    }

    @Test
    public void testBuildDailyRunReport_ContainsOrders() {
        reportData.getPlannedOrders().add(OrderData.builder()
                .symbol("SOXL")
                .action("BUY")
                .orderType("MKT")
                .quantity(10)
                .estimatedPrice(25.0)
                .estimatedCost(250.0)
                .status("PLANNED")
                .build());

        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("Orders"));
        assertTrue(html.contains("BUY"));
        assertTrue(html.contains("MKT"));
    }

    @Test
    public void testBuildAssetReport() {
        String html = builder.buildAssetReport(reportData);

        assertNotNull(html);
        assertTrue(html.contains("Asset Report"));
        assertTrue(html.contains("TestPortfolio"));
    }

    @Test
    public void testHtmlEscaping() {
        reportData.addWarning("Test <script>alert('xss')</script> message");
        String html = builder.buildDailyRunReport(reportData);

        // Should escape HTML characters
        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
    }

    @Test
    public void testOutOfBandStatus() {
        // SOXL is above max (15% > 12%)
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("status-alert") || html.contains("ABOVE"));
    }

    @Test
    public void testInBandStatus() {
        // SPXL is within band
        String html = builder.buildDailyRunReport(reportData);

        assertTrue(html.contains("status-ok") || html.contains("OK"));
    }

    // Helper method to create test data

    private ReportDataCollector createTestReportData() {
        ReportDataCollector data = new ReportDataCollector();

        // Simulate collectFromPortfolio by manually setting values
        // Using reflection or direct access to test
        data.getStockAllocations().add(StockAllocationData.builder()
                .symbol("SOXL")
                .currentShare(0.15)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .marketValue(15000.0)
                .needsRebalance(true)
                .build());

        data.getStockAllocations().add(StockAllocationData.builder()
                .symbol("SPXL")
                .currentShare(0.40)
                .targetShare(0.40)
                .minShare(0.36)
                .maxShare(0.44)
                .marketValue(40000.0)
                .needsRebalance(false)
                .build());

        // Set portfolio info via reflection or use a test-friendly approach
        try {
            var portfolioNameField = ReportDataCollector.class.getDeclaredField("portfolioName");
            portfolioNameField.setAccessible(true);
            portfolioNameField.set(data, "TestPortfolio");

            var accountNameField = ReportDataCollector.class.getDeclaredField("accountName");
            accountNameField.setAccessible(true);
            accountNameField.set(data, "TEST123");

            var totalMVField = ReportDataCollector.class.getDeclaredField("totalMarketValue");
            totalMVField.setAccessible(true);
            totalMVField.set(data, 100000.0);

            var cashValueField = ReportDataCollector.class.getDeclaredField("cashValue");
            cashValueField.setAccessible(true);
            cashValueField.set(data, 45000.0);

            var cashAvailField = ReportDataCollector.class.getDeclaredField("cashAvailable");
            cashAvailField.setAccessible(true);
            cashAvailField.set(data, 40000.0);

            var daysField = ReportDataCollector.class.getDeclaredField("daysSinceRebalance");
            daysField.setAccessible(true);
            daysField.set(data, 5L);
        } catch (Exception e) {
            // Fallback - tests will still run but with default values
        }

        return data;
    }
}
