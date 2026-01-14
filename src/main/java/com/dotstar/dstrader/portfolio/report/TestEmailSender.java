package com.dotstar.dstrader.portfolio.report;

import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.SendMail;
import com.ib.client.Types;

import javax.mail.MessagingException;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Utility class to send test emails with fake portfolio data.
 * Use this to verify email formatting and chart generation.
 *
 * Usage: java -cp target/classes com.dotstar.dstrader.portfolio.report.TestEmailSender
 */
public class TestEmailSender {

    public static void main(String[] args) {
        try {
            TestEmailSender sender = new TestEmailSender();

            // Send both email types
            System.out.println("=== Sending Daily Run Report ===");
            sender.sendDailyRunTestEmail();

            System.out.println("\n=== Sending Asset Report ===");
            sender.sendAssetReportTestEmail();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void sendDailyRunTestEmail() throws IOException, MessagingException {
        System.out.println("Generating Daily Run test email with fake data...");

        // Create fake report data with orders (trading activity)
        ReportDataCollector reportData = createFakeReportData();

        // Add some orders to show trading activity
        reportData.getPlannedOrders().add(OrderData.builder()
                .symbol("SOXL").action("SELL").orderType("MKT")
                .quantity(50).estimatedPrice(25.50).estimatedCost(-1275.0)
                .status("FILLED").build());
        reportData.getPlannedOrders().add(OrderData.builder()
                .symbol("SPXL").action("BUY").orderType("MKT")
                .quantity(8).estimatedPrice(152.30).estimatedCost(1218.40)
                .status("FILLED").build());

        // Generate fake allocation history
        List<AllocationSnapshot> history = createFakeAllocationHistory();

        // Generate per-stock charts with bands
        Map<String, String> chartPaths = generatePerStockCharts(history, "daily");

        // Build HTML email
        HtmlEmailBuilder htmlBuilder = new HtmlEmailBuilder();
        String htmlBody = htmlBuilder.buildDailyRunReportWithCharts(reportData, chartPaths.keySet());

        String subject = "[DSTrader][TEST] Daily Run Report - " +
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

        System.out.println("Sending Daily Run email with " + chartPaths.size() + " charts...");
        SendMail.sendHtmlMailWithInlineImages(
                new String[]{"redacted2@users.noreply"},
                subject,
                htmlBody,
                new String[]{},
                chartPaths
        );

        System.out.println("Daily Run test email sent!");
    }

    public void sendAssetReportTestEmail() throws IOException, MessagingException {
        System.out.println("Generating Asset Report test email (simple)...");

        // Create minimal report data for asset report
        ReportDataCollector reportData = createFakeReportData();

        // Add some errors to show error reporting (like the real errors from emails.log)
        reportData.addError("com.ib.client.EReader$InvalidMessageLengthException: message is too long: 905982464");
        reportData.addError("java.lang.NumberFormatException: For input string: \"AccruedCash\"");
        reportData.addWarning("Connection temporarily lost, reconnected after 2 minutes");

        // List of prices that were sent
        List<String> pricesUpdated = Arrays.asList("SPXL", "SOXL", "TECL", "IAU", "ETH", "BTC");

        // Build simple HTML email (no charts for asset report)
        HtmlEmailBuilder htmlBuilder = new HtmlEmailBuilder();
        String htmlBody = htmlBuilder.buildAssetReportSimple(reportData, pricesUpdated);

        String subject = "[DSTrader][TEST] Asset Report - Failed - " +
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

        System.out.println("Sending simple Asset Report email...");
        SendMail.sendHtmlMail(
                new String[]{"redacted2@users.noreply"},
                subject,
                htmlBody
        );

        System.out.println("Asset Report test email sent!");
    }

    private List<AllocationSnapshot> createFakeAllocationHistory() {
        List<AllocationSnapshot> history = new ArrayList<>();
        Random random = new Random(42);

        // Generate 30 days of history
        for (int daysBack = 30; daysBack >= 0; daysBack--) {
            LocalDate date = LocalDate.now().minusDays(daysBack);
            String dateStr = date.format(PortfolioUtils.dateDashFormatter);

            Map<String, AllocationSnapshot.StockSnapshot> stocks = new HashMap<>();

            // SOXL: Band changes at day 15 (from 10%±2% to 15%±3%)
            // Simulates increasing allocation target midway
            boolean afterBandChange = daysBack < 15;
            double soxlTarget = afterBandChange ? 0.15 : 0.10;
            double soxlDev = afterBandChange ? 0.03 : 0.02;
            // Price trends up to follow the new target
            double soxlShare = afterBandChange
                    ? 0.14 + random.nextGaussian() * 0.015
                    : 0.10 + random.nextGaussian() * 0.01;
            soxlShare = Math.max(0.05, Math.min(0.20, soxlShare));
            stocks.put("SOXL", AllocationSnapshot.StockSnapshot.builder()
                    .symbol("SOXL")
                    .currentShare(soxlShare)
                    .targetShare(soxlTarget)
                    .minShare(soxlTarget - soxlDev)
                    .maxShare(soxlTarget + soxlDev)
                    .marketValue(soxlShare * 100000)
                    .build());

            // SPXL: stable around target
            double spxlShare = 0.40 + random.nextGaussian() * 0.02;
            spxlShare = Math.max(0.32, Math.min(0.48, spxlShare));
            stocks.put("SPXL", AllocationSnapshot.StockSnapshot.builder()
                    .symbol("SPXL")
                    .currentShare(spxlShare)
                    .targetShare(0.40)
                    .minShare(0.36)
                    .maxShare(0.44)
                    .marketValue(spxlShare * 100000)
                    .build());

            // IAU: stable
            double iauShare = 0.10 + random.nextGaussian() * 0.01;
            iauShare = Math.max(0.05, Math.min(0.15, iauShare));
            stocks.put("IAU", AllocationSnapshot.StockSnapshot.builder()
                    .symbol("IAU")
                    .currentShare(iauShare)
                    .targetShare(0.10)
                    .minShare(0.05)
                    .maxShare(0.15)
                    .marketValue(iauShare * 100000)
                    .build());

            history.add(AllocationSnapshot.builder()
                    .date(dateStr)
                    .stocks(stocks)
                    .build());
        }

        return history;
    }

    private Map<String, String> generatePerStockCharts(List<AllocationSnapshot> history, String prefix) {
        Map<String, String> chartPaths = new LinkedHashMap<>();
        AllocationBandChartGenerator chartGen = new AllocationBandChartGenerator();

        String[] symbols = {"SOXL", "SPXL", "IAU"};
        for (String symbol : symbols) {
            try {
                String chartPath = "logs/test-" + prefix + "-chart-" + symbol + ".png";
                var chart = chartGen.createStockChartFromHistory(symbol, history);
                chartGen.saveAsPng(chart, chartPath, 600, 300);
                chartPaths.put(symbol, chartPath);
                System.out.println("Generated chart: " + chartPath);
            } catch (Exception e) {
                System.err.println("Failed to generate chart for " + symbol + ": " + e.getMessage());
            }
        }

        return chartPaths;
    }

    private ReportDataCollector createFakeReportData() {
        ReportDataCollector data = new ReportDataCollector();

        // Set portfolio info
        data.setPortfolioName("Growth Portfolio");
        data.setAccountName("U0000003");

        // Add fake stock allocations (all within bands for clean test)
        data.getStockAllocations().add(StockAllocationData.builder()
                .symbol("SOXL")
                .currentShare(0.11)
                .targetShare(0.10)
                .minShare(0.08)
                .maxShare(0.12)
                .marketValue(11000.0)
                .price(25.50)
                .position(431)
                .needsRebalance(false)
                .build());

        data.getStockAllocations().add(StockAllocationData.builder()
                .symbol("SPXL")
                .currentShare(0.41)
                .targetShare(0.40)
                .minShare(0.36)
                .maxShare(0.44)
                .marketValue(41000.0)
                .price(152.30)
                .position(269)
                .needsRebalance(false)
                .build());

        data.getStockAllocations().add(StockAllocationData.builder()
                .symbol("IAU")
                .currentShare(0.10)
                .targetShare(0.10)
                .minShare(0.05)
                .maxShare(0.15)
                .marketValue(10000.0)
                .price(45.20)
                .position(221)
                .needsRebalance(false)
                .build());

        data.getStockAllocations().add(StockAllocationData.builder()
                .symbol("CASH")
                .currentShare(0.38)
                .targetShare(0.40)
                .minShare(0.35)
                .maxShare(0.45)
                .marketValue(38000.0)
                .price(1.0)
                .position(38000)
                .needsRebalance(false)
                .build());

        // Set portfolio numeric values
        data.setTotalMarketValue(100000.0);
        data.setCashValue(38000.0);
        data.setCashAvailable(35000.0);
        data.setDaysSinceRebalance(5);

        // Set previous run data for comparison display
        data.setPreviousTotalMarketValue(98500.0);  // Total is now 100000, so +1500 (+1.5%)
        data.setPreviousRunDate("2026-01-12");

        // Add info only (no warnings for clean test)
        data.addInfo("Portfolio last rebalanced 5 days ago");
        data.addReason("Scheduled daily check");

        return data;
    }

    private String generateFakeChart() {
        try {
            AllocationBandChartGenerator chartGen = new AllocationBandChartGenerator();

            // Create fake historical data (30 days)
            Random random = new Random(42);  // Fixed seed for reproducibility
            LocalDateTime now = LocalDateTime.now();

            for (int i = 30; i >= 0; i--) {
                LocalDateTime date = now.minusDays(i);
                Portfolio fakePortfolio = createFakePortfolio(random, i);
                chartGen.addSnapshot(date, fakePortfolio, "|before|");
            }

            String chartPath = "logs/test-allocation-chart.png";
            chartGen.saveAsPng(chartGen.createAllStocksChart(), chartPath, 800, 400);

            System.out.println("Generated test chart: " + chartPath);
            return chartPath;
        } catch (Exception e) {
            System.err.println("Failed to generate chart: " + e.getMessage());
            return null;
        }
    }

    private Portfolio createFakePortfolio(Random random, int daysAgo) throws Exception {
        // Create minimal fake portfolio for chart testing
        Portfolio portfolio = new Portfolio();
        portfolio.setName("TestPortfolio");
        portfolio.addTag("|before|");

        double totalValue = 100000.0;

        // Simulate stock prices with some random walk
        double soxlBase = 0.10 + (30 - daysAgo) * 0.002 + random.nextGaussian() * 0.01;
        double spxlBase = 0.40 + random.nextGaussian() * 0.02;
        double iauBase = 0.10 + random.nextGaussian() * 0.01;

        // Clamp to valid ranges
        soxlBase = Math.max(0.05, Math.min(0.20, soxlBase));
        spxlBase = Math.max(0.30, Math.min(0.50, spxlBase));
        iauBase = Math.max(0.05, Math.min(0.15, iauBase));

        StockInfo soxl = new StockInfo();
        soxl.setSymbol("SOXL");
        soxl.setType(Types.SecType.STK);
        soxl.setTargetShare(0.10);
        soxl.setDeviationTrigger(0.02);
        soxl.setPrice(25.0);
        soxl.setPosition((soxlBase * totalValue) / 25.0);
        portfolio.addStock(soxl);

        StockInfo spxl = new StockInfo();
        spxl.setSymbol("SPXL");
        spxl.setType(Types.SecType.STK);
        spxl.setTargetShare(0.40);
        spxl.setDeviationTrigger(0.04);
        spxl.setPrice(150.0);
        spxl.setPosition((spxlBase * totalValue) / 150.0);
        portfolio.addStock(spxl);

        StockInfo iau = new StockInfo();
        iau.setSymbol("IAU");
        iau.setType(Types.SecType.STK);
        iau.setTargetShare(0.10);
        iau.setDeviationTrigger(0.05);
        iau.setPrice(45.0);
        iau.setPosition((iauBase * totalValue) / 45.0);
        portfolio.addStock(iau);

        portfolio.setCashValue(totalValue * (1 - soxlBase - spxlBase - iauBase));
        portfolio.updateTotalMarketValue();

        return portfolio;
    }

}
