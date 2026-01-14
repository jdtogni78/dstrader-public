package com.dotstar.dstrader.standalone.report;

import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.report.AllocationBandChartGenerator;
import com.ib.client.Types;
import org.jfree.chart.JFreeChart;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.io.File;
import java.time.LocalDateTime;
import java.util.Random;

import static org.testng.Assert.*;

/**
 * Tests for AllocationBandChartGenerator.
 * Verifies chart generation with mock portfolio data.
 */
public class TestAllocationBandChartGenerator {

    private AllocationBandChartGenerator chartGenerator;

    @BeforeMethod
    public void setUp() {
        chartGenerator = new AllocationBandChartGenerator();
    }

    @Test
    public void testCreateEmptyChart() {
        // With no data, should create empty chart without error
        JFreeChart chart = chartGenerator.createAllStocksChart();
        assertNotNull(chart);
        assertEquals(chart.getTitle().getText(), "Portfolio Allocation Over Time");
    }

    @Test
    public void testCreateChartWithData() throws Exception {
        // Add some fake data
        addFakeHistory(7);

        JFreeChart chart = chartGenerator.createAllStocksChart();
        assertNotNull(chart);
        assertNotNull(chart.getXYPlot());
        assertTrue(chart.getXYPlot().getDataset().getSeriesCount() > 0);
    }

    @Test
    public void testCreateStockAllocationChart() throws Exception {
        addFakeHistory(10);

        JFreeChart chart = chartGenerator.createStockAllocationChart("SOXL");
        assertNotNull(chart);
        assertTrue(chart.getTitle().getText().contains("SOXL"));
    }

    @Test
    public void testSaveAsPng() throws Exception {
        addFakeHistory(5);

        String testPath = "target/test-chart.png";
        JFreeChart chart = chartGenerator.createAllStocksChart();

        chartGenerator.saveAsPng(chart, testPath, 800, 400);

        File file = new File(testPath);
        assertTrue(file.exists(), "PNG file should be created");
        assertTrue(file.length() > 0, "PNG file should not be empty");

        // Clean up
        file.delete();
    }

    @Test
    public void testGenerateReportChart() throws Exception {
        addFakeHistory(10);

        String chartPath = chartGenerator.generateReportChart("target", "TestAccount");

        assertNotNull(chartPath);
        assertTrue(chartPath.contains("TestAccount"));

        File file = new File(chartPath);
        assertTrue(file.exists());
        assertTrue(file.length() > 1000, "Chart PNG should be reasonable size");

        // Clean up
        file.delete();
    }

    @Test
    public void testBandComparisonChart() throws Exception {
        addFakeHistory(10);

        JFreeChart chart = chartGenerator.createBandComparisonChart();
        assertNotNull(chart);
        assertTrue(chart.getTitle().getText().contains("Deviation"));
    }

    @Test
    public void testFilterTag() throws Exception {
        // Add data with different tags
        Portfolio beforePortfolio = createFakePortfolio(new Random(1), 0);
        beforePortfolio.addTag("|before|");

        Portfolio afterPortfolio = createFakePortfolio(new Random(2), 0);
        afterPortfolio.addTag("|after|");

        LocalDateTime now = LocalDateTime.now();
        chartGenerator.addSnapshot(now, beforePortfolio, "|before|");
        chartGenerator.addSnapshot(now, afterPortfolio, "|after|");

        // Default filter is |before|
        JFreeChart chart = chartGenerator.createAllStocksChart();
        assertNotNull(chart);

        // Change filter to |after|
        chartGenerator.setFilterTag("|after|");
        chart = chartGenerator.createAllStocksChart();
        assertNotNull(chart);
    }

    @Test
    public void testChartDataAccuracy() throws Exception {
        // Create specific data points to verify chart accuracy
        Portfolio p1 = createFakePortfolio(0.10, 0.40, 0.10);  // At target
        Portfolio p2 = createFakePortfolio(0.15, 0.40, 0.10);  // SOXL above target

        LocalDateTime day1 = LocalDateTime.now().minusDays(1);
        LocalDateTime day2 = LocalDateTime.now();

        chartGenerator.addSnapshot(day1, p1, "|before|");
        chartGenerator.addSnapshot(day2, p2, "|before|");

        JFreeChart chart = chartGenerator.createStockAllocationChart("SOXL");
        assertNotNull(chart);

        // The chart should have data points
        assertTrue(chart.getXYPlot().getDataset(1).getItemCount(0) >= 2);
    }

    // Helper methods

    private void addFakeHistory(int days) throws Exception {
        Random random = new Random(42);
        LocalDateTime now = LocalDateTime.now();

        for (int i = days; i >= 0; i--) {
            LocalDateTime date = now.minusDays(i);
            Portfolio portfolio = createFakePortfolio(random, i);
            chartGenerator.addSnapshot(date, portfolio, "|before|");
        }
    }

    private Portfolio createFakePortfolio(Random random, int daysAgo) throws Exception {
        double soxlShare = 0.10 + (30 - daysAgo) * 0.001 + random.nextGaussian() * 0.01;
        double spxlShare = 0.40 + random.nextGaussian() * 0.02;
        double iauShare = 0.10 + random.nextGaussian() * 0.01;

        soxlShare = Math.max(0.05, Math.min(0.20, soxlShare));
        spxlShare = Math.max(0.30, Math.min(0.50, spxlShare));
        iauShare = Math.max(0.05, Math.min(0.15, iauShare));

        return createFakePortfolio(soxlShare, spxlShare, iauShare);
    }

    private Portfolio createFakePortfolio(double soxlShare, double spxlShare, double iauShare) throws Exception {
        Portfolio portfolio = new Portfolio();
        portfolio.setName("TestPortfolio");
        portfolio.addTag("|before|");

        double totalValue = 100000.0;

        StockInfo soxl = new StockInfo();
        soxl.setSymbol("SOXL");
        soxl.setType(Types.SecType.STK);
        soxl.setTargetShare(0.10);
        soxl.setDeviationTrigger(0.02);
        soxl.setPrice(25.0);
        soxl.setPosition((soxlShare * totalValue) / 25.0);
        portfolio.addStock(soxl);

        StockInfo spxl = new StockInfo();
        spxl.setSymbol("SPXL");
        spxl.setType(Types.SecType.STK);
        spxl.setTargetShare(0.40);
        spxl.setDeviationTrigger(0.04);
        spxl.setPrice(150.0);
        spxl.setPosition((spxlShare * totalValue) / 150.0);
        portfolio.addStock(spxl);

        StockInfo iau = new StockInfo();
        iau.setSymbol("IAU");
        iau.setType(Types.SecType.STK);
        iau.setTargetShare(0.10);
        iau.setDeviationTrigger(0.05);
        iau.setPrice(45.0);
        iau.setPosition((iauShare * totalValue) / 45.0);
        portfolio.addStock(iau);

        double cashShare = 1.0 - soxlShare - spxlShare - iauShare;
        portfolio.setCashValue(cashShare * totalValue);
        portfolio.updateTotalMarketValue();

        return portfolio;
    }
}
