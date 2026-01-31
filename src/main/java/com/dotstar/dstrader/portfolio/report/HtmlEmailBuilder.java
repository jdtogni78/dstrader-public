package com.dotstar.dstrader.portfolio.report;

import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Generates HTML email content for portfolio reports.
 * Uses inline CSS for email client compatibility.
 */
public class HtmlEmailBuilder {

    private static final NumberFormat CURRENCY = NumberFormat.getCurrencyInstance(Locale.US);
    private static final NumberFormat PERCENT = NumberFormat.getPercentInstance(Locale.US);
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // Colors matching the chart colors for each symbol
    private static final String[] SYMBOL_COLORS = {
            "#0077BB",  // Blue
            "#DC322F",  // Red
            "#009988",  // Teal
            "#E69F00",  // Orange
            "#CC3399",  // Magenta
            "#56B4E9",  // Sky blue
            "#009E73",  // Green
            "#D55E00",  // Vermillion
            "#800080",  // Purple
            "#008080"   // Dark teal
    };
    private static final java.util.Map<String, String> symbolColorMap = new java.util.HashMap<>();
    private static int colorIdx = 0;

    static {
        PERCENT.setMinimumFractionDigits(1);
        PERCENT.setMaximumFractionDigits(1);
    }

    private String getColorForSymbol(String symbol) {
        if (!symbolColorMap.containsKey(symbol)) {
            symbolColorMap.put(symbol, SYMBOL_COLORS[colorIdx % SYMBOL_COLORS.length]);
            colorIdx++;
        }
        return symbolColorMap.get(symbol);
    }

    /**
     * Build complete HTML email for daily run report.
     */
    public String buildDailyRunReport(ReportDataCollector data) {
        StringBuilder html = new StringBuilder();

        html.append(docStart());
        html.append(cssStyles());
        html.append(bodyStart());

        // Header with status
        html.append(buildHeader(data));

        // Highlights bar (contains all key metrics)
        html.append(buildHighlightsBar(data));

        // Allocation table
        html.append(buildAllocationTable(data));

        // Orders section (if any)
        if (!data.getPlannedOrders().isEmpty()) {
            html.append(buildOrdersTable(data));
        }

        // Warnings section
        if (data.hasWarnings()) {
            html.append(buildWarningsSection(data));
        }

        // Errors section
        if (data.hasErrors()) {
            html.append(buildErrorsSection(data));
        }

        // Reasons section
        if (!data.getReasons().isEmpty()) {
            html.append(buildReasonsSection(data));
        }

        // Chart reference
        html.append(buildChartSection(data));

        // Footer
        html.append(buildFooter());

        html.append(bodyEnd());
        html.append(docEnd());

        return html.toString();
    }

    /**
     * Build complete HTML email for daily run report with multiple per-stock charts.
     */
    public String buildDailyRunReportWithCharts(ReportDataCollector data, Set<String> stockSymbols) {
        StringBuilder html = new StringBuilder();

        html.append(docStart());
        html.append(cssStyles());
        html.append(bodyStart());

        // Header with status
        html.append(buildHeader(data));

        // Highlights bar (contains all key metrics)
        html.append(buildHighlightsBar(data));

        // Allocation table
        html.append(buildAllocationTable(data));

        // Orders section (if any) - before charts
        if (!data.getPlannedOrders().isEmpty()) {
            html.append(buildOrdersTable(data));
        }

        // Per-stock charts section
        html.append(buildChartsSection(stockSymbols));

        // Warnings section
        if (data.hasWarnings()) {
            html.append(buildWarningsSection(data));
        }

        // Errors section
        if (data.hasErrors()) {
            html.append(buildErrorsSection(data));
        }

        // Reasons section
        if (!data.getReasons().isEmpty()) {
            html.append(buildReasonsSection(data));
        }

        // Footer
        html.append(buildFooter());

        html.append(bodyEnd());
        html.append(docEnd());

        return html.toString();
    }

    private String buildChartsSection(Set<String> stockSymbols) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='section'>\n");
        sb.append("<h2>Allocation History (Last 60 Days)</h2>\n");
        sb.append("<p style='font-size: 12px; color: #666;'><em>Green shaded area shows trading band (min-max). Line shows current allocation.</em></p>\n");

        // 2-column grid for charts
        sb.append("<table class='charts-grid'><tr>\n");
        int idx = 0;
        for (String symbol : stockSymbols) {
            if (idx > 0 && idx % 2 == 0) {
                sb.append("</tr><tr>\n");
            }
            sb.append("<td class='chart-cell'>\n");
            sb.append("<img src='cid:chart-").append(symbol).append("' alt='")
                    .append(symbol).append(" Chart' style='width: 100%; height: auto; border: 1px solid #ddd; border-radius: 4px;'/>\n");
            sb.append("</td>\n");
            idx++;
        }
        // Fill empty cell if odd number
        if (idx % 2 == 1) {
            sb.append("<td class='chart-cell'></td>\n");
        }
        sb.append("</tr></table>\n");

        sb.append("</div>\n");
        return sb.toString();
    }

    /**
     * Build simple HTML for asset report email.
     * Asset reports are about sending price updates to familyfund - keep it simple.
     */
    public String buildAssetReport(ReportDataCollector data) {
        return buildAssetReportSimple(data, null);
    }

    /**
     * Build simple HTML for asset report with optional price list.
     */
    public String buildAssetReportSimple(ReportDataCollector data, List<String> pricesUpdated) {
        StringBuilder html = new StringBuilder();

        html.append(docStart());
        html.append(cssStylesSimple());
        html.append(bodyStart());

        // Compact header with status
        String statusClass = getStatusClass(data);
        String statusEmoji = data.hasErrors() ? "❌" : (data.hasWarnings() ? "⚠️" : "✓");

        html.append("<div class='header ").append(statusClass).append("'>\n");
        html.append("<h2>").append(statusEmoji).append(" Asset Report - ").append(data.getStatusSummary()).append("</h2>\n");
        html.append("<p>").append(nullSafe(data.getDisplayName())).append(" (").append(nullSafe(data.getAccountName())).append(") | ");
        html.append(formatDateTime(data.getProcessingTime())).append("</p>\n");
        html.append("</div>\n");

        // Quick stats bar
        html.append("<div class='quick-stats'>\n");
        html.append("<span class='stat'><strong>").append(CURRENCY.format(data.getTotalMarketValue())).append("</strong> Total</span>\n");
        html.append("<span class='stat'><strong>").append(data.getStockAllocations().size()).append("</strong> Positions</span>\n");
        if (pricesUpdated != null && !pricesUpdated.isEmpty()) {
            html.append("<span class='stat'><strong>").append(pricesUpdated.size()).append("</strong> Prices Sent</span>\n");
        }
        html.append("</div>\n");

        // Prices updated (if provided)
        if (pricesUpdated != null && !pricesUpdated.isEmpty()) {
            html.append("<div class='prices-section'>\n");
            html.append("<strong>Prices Updated:</strong> ").append(String.join(", ", pricesUpdated)).append("\n");
            html.append("</div>\n");
        }

        // Errors section (red box) - prominent if present
        if (data.hasErrors()) {
            html.append("<div class='error-box'>\n");
            html.append("<strong>Errors:</strong>\n<ul>\n");
            for (String error : data.getErrors()) {
                html.append("<li>").append(escapeHtml(error)).append("</li>\n");
            }
            html.append("</ul>\n</div>\n");
        }

        // Warnings section (yellow box)
        if (data.hasWarnings()) {
            html.append("<div class='warning-box'>\n");
            html.append("<strong>Warnings:</strong>\n<ul>\n");
            for (String warn : data.getWarnings()) {
                html.append("<li>").append(escapeHtml(warn)).append("</li>\n");
            }
            html.append("</ul>\n</div>\n");
        }

        // Simple footer
        html.append("<p class='footer'>DSTrader Asset Report</p>\n");

        html.append(bodyEnd());
        html.append(docEnd());

        return html.toString();
    }

    private String cssStylesSimple() {
        return """
                <style>
                body { font-family: Arial, sans-serif; margin: 0; padding: 15px; background: #f5f5f5; }
                .header { padding: 15px; margin-bottom: 15px; border-radius: 5px; color: white; }
                .header h2 { margin: 0 0 5px 0; }
                .header p { margin: 0; opacity: 0.9; font-size: 13px; }
                .header-success { background: #28a745; }
                .header-warning { background: #ffc107; color: #333; }
                .header-error { background: #dc3545; }
                .header-ok { background: #6c757d; }
                .quick-stats { background: #fff; padding: 12px 15px; margin-bottom: 15px; border-radius: 5px; }
                .stat { margin-right: 25px; color: #555; }
                .prices-section { background: #e8f5e9; padding: 10px 15px; margin-bottom: 15px; border-radius: 5px; border-left: 4px solid #28a745; }
                .error-box { background: #f8d7da; border: 1px solid #f5c6cb; padding: 12px; margin-bottom: 15px; border-radius: 5px; }
                .warning-box { background: #fff3cd; border: 1px solid #ffc107; padding: 12px; margin-bottom: 15px; border-radius: 5px; }
                .error-box ul, .warning-box ul { margin: 5px 0 0 0; padding-left: 20px; }
                .footer { color: #999; font-size: 11px; text-align: center; margin-top: 20px; }
                </style>
                """;
    }

    /**
     * Build HTML for asset report with inline charts.
     */
    public String buildAssetReportWithCharts(ReportDataCollector data, Set<String> stockSymbols) {
        StringBuilder html = new StringBuilder();

        html.append(docStart());
        html.append(cssStyles());
        html.append(bodyStart());

        // Header with status
        html.append(buildHeader(data));

        // Highlights bar
        html.append(buildHighlightsBar(data));

        // Per-stock charts section (same as daily run)
        if (stockSymbols != null && !stockSymbols.isEmpty()) {
            html.append(buildChartsSection(stockSymbols));
        }

        // Warnings section
        if (data.hasWarnings()) {
            html.append(buildWarningsSection(data));
        }

        // Errors section
        if (data.hasErrors()) {
            html.append(buildErrorsSection(data));
        }

        // Footer
        html.append(buildFooter());

        html.append(bodyEnd());
        html.append(docEnd());

        return html.toString();
    }

    // Section builders

    private String buildHeader(ReportDataCollector data) {
        // Minimal header - just title and time
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='header-minimal'>\n");
        sb.append("<span class='title'>DSTrader Daily Report </span>\n");
        sb.append("<span class='time'> | ").append(formatDateTime(data.getProcessingTime())).append("</span>\n");
        sb.append("</div>\n");
        return sb.toString();
    }

    private String buildHighlightsBar(ReportDataCollector data) {
        StringBuilder sb = new StringBuilder();

        // Bar color based on status
        String barClass = getHighlightsBarClass(data);
        sb.append("<table class='highlights-bar ").append(barClass).append("'><tr>\n");

        // Status
        String statusEmoji = data.hasErrors() ? "✗" : (data.hasWarnings() ? "!" : "✓");
        sb.append("<td>");
        sb.append("<div class='highlight-value highlight-status'>").append(statusEmoji).append("</div>");
        sb.append("<div class='highlight-label'>").append(data.getStatusSummary()).append("</div>");
        sb.append("</td>\n");

        // Portfolio / Account
        sb.append("<td>");
        sb.append("<div class='highlight-value highlight-name'>").append(nullSafe(data.getDisplayName())).append("</div>");
        sb.append("<div class='highlight-label'>").append(nullSafe(data.getAccountName())).append("</div>");
        sb.append("</td>\n");

        // Total Value with change
        sb.append("<td>");
        sb.append("<div class='highlight-value'>").append(CURRENCY.format(data.getTotalMarketValue())).append("</div>");
        if (data.hasPreviousData()) {
            Double change = data.getMarketValueChange();
            Double changePct = data.getMarketValueChangePercent();
            String changeClass = change >= 0 ? "highlight-change-up" : "highlight-change-down";
            String arrow = change >= 0 ? "↑" : "↓";
            String sign = change >= 0 ? "+" : "";
            sb.append("<div class='highlight-change ").append(changeClass).append("'>")
                    .append(arrow).append(" ").append(sign).append(CURRENCY.format(change))
                    .append(" (").append(sign).append(String.format("%.1f%%", changePct * 100)).append(")")
                    .append("</div>");
        }
        sb.append("<div class='highlight-label'>TOTAL VALUE</div>");
        sb.append("</td>\n");

        // Cash Available
        sb.append("<td>");
        sb.append("<div class='highlight-value'>").append(CURRENCY.format(data.getCashAvailable())).append("</div>");
        sb.append("<div class='highlight-label'>CASH AVAILABLE</div>");
        sb.append("</td>\n");

        // Cash % of portfolio
        double cashPct = data.getTotalMarketValue() > 0 ?
                data.getCashValue() / data.getTotalMarketValue() : 0;
        sb.append("<td>");
        sb.append("<div class='highlight-value'>").append(String.format("%.1f%%", cashPct * 100)).append("</div>");
        sb.append("<div class='highlight-label'>CASH %</div>");
        sb.append("</td>\n");

        // Days Since Rebalance
        long days = data.getDaysSinceRebalance();
        String daysClass = days > 30 ? "highlight-warning" : "";
        sb.append("<td>");
        sb.append("<div class='highlight-value ").append(daysClass).append("'>").append(days).append("</div>");
        sb.append("<div class='highlight-label'>DAYS SINCE REBAL</div>");
        sb.append("</td>\n");

        // Stocks needing rebalance
        long needsRebal = data.getStockAllocations().stream()
                .filter(s -> !s.isWithinBand()).count();
        String rebalClass = needsRebal > 0 ? "highlight-alert" : "highlight-ok";
        sb.append("<td>");
        sb.append("<div class='highlight-value ").append(rebalClass).append("'>").append(needsRebal).append("</div>");
        sb.append("<div class='highlight-label'>OUT OF BAND</div>");
        sb.append("</td>\n");

        // Orders count
        int orderCount = data.getPlannedOrders().size();
        String orderClass = orderCount > 0 ? "highlight-warning" : "";
        sb.append("<td>");
        sb.append("<div class='highlight-value ").append(orderClass).append("'>").append(orderCount).append("</div>");
        sb.append("<div class='highlight-label'>ORDERS</div>");
        sb.append("</td>\n");

        sb.append("</tr></table>\n");

        // Previous run info
        if (data.hasPreviousData() && data.getPreviousRunDate() != null) {
            sb.append("<div class='previous-run-info'>vs previous run: ").append(data.getPreviousRunDate()).append("</div>\n");
        }

        return sb.toString();
    }

    private String getHighlightsBarClass(ReportDataCollector data) {
        if (data.hasErrors()) return "bar-error";
        if (data.hasWarnings()) return "bar-warning";
        return "bar-ok";
    }

    private String buildSummarySection(ReportDataCollector data) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='section'>\n");
        sb.append("<h2>Portfolio Summary</h2>\n");
        sb.append("<table class='summary-table'>\n");
        sb.append("<tr><td>Total Market Value</td><td class='value'>")
                .append(CURRENCY.format(data.getTotalMarketValue())).append("</td></tr>\n");
        sb.append("<tr><td>Cash Value</td><td class='value'>")
                .append(CURRENCY.format(data.getCashValue())).append("</td></tr>\n");
        sb.append("<tr><td>Cash Available for Trades</td><td class='value'>")
                .append(CURRENCY.format(data.getCashAvailable())).append("</td></tr>\n");
        sb.append("<tr><td>Days Since Rebalance</td><td class='value'>")
                .append(data.getDaysSinceRebalance()).append("</td></tr>\n");
        sb.append("</table>\n");
        sb.append("</div>\n");
        return sb.toString();
    }

    private String buildAllocationTable(ReportDataCollector data) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='section'>\n");
        sb.append("<h2>Current Allocations</h2>\n");
        sb.append("<table class='data-table'>\n");
        sb.append("<tr><th>Symbol</th><th>Current</th><th>vs Target</th><th>Target</th><th>Value</th><th>Status</th></tr>\n");

        // Sort by market value descending
        List<StockAllocationData> sortedStocks = data.getStockAllocations().stream()
                .sorted((a, b) -> Double.compare(b.getMarketValue(), a.getMarketValue()))
                .toList();

        for (StockAllocationData stock : sortedStocks) {
            String symbolColor = getColorForSymbol(stock.getSymbol());
            String statusClass = stock.isWithinBand() ? "status-ok" : "status-alert";
            String status = getStockStatus(stock);

            // Calculate difference from target
            double diff = stock.getCurrentShare() - stock.getTargetShare();
            String diffStr = formatDifference(diff);
            String diffClass = diff > 0 ? "diff-up" : (diff < 0 ? "diff-down" : "diff-neutral");

            // Calculate deviation (half the band width)
            double deviation = (stock.getMaxShare() - stock.getMinShare()) / 2;

            sb.append("<tr>");
            // Symbol with colored indicator
            sb.append("<td><span style='color: ").append(symbolColor)
                    .append("; font-size: 18px;'>●</span> <strong>").append(stock.getSymbol()).append("</strong></td>");
            // Current with color
            sb.append("<td style='color: ").append(symbolColor).append("; font-weight: bold;'>")
                    .append(formatPercent(stock.getCurrentShare())).append("</td>");
            // Difference from target with arrow
            sb.append("<td class='").append(diffClass).append("'>").append(diffStr).append("</td>");
            // Target with ± deviation
            sb.append("<td>").append(formatPercent(stock.getTargetShare()))
                    .append(" ±").append(String.format("%.0f%%", deviation * 100)).append("</td>");
            sb.append("<td class='value'>").append(CURRENCY.format(stock.getMarketValue())).append("</td>");
            sb.append("<td class='").append(statusClass).append("'>").append(status).append("</td>");
            sb.append("</tr>\n");
        }

        sb.append("</table>\n");
        sb.append("</div>\n");
        return sb.toString();
    }

    private String formatDifference(double diff) {
        String arrow = diff > 0.001 ? "↑" : (diff < -0.001 ? "↓" : "→");
        String sign = diff > 0 ? "+" : "";
        return arrow + " " + sign + String.format("%.1f%%", diff * 100);
    }

    private String buildOrdersTable(ReportDataCollector data) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='section'>\n");
        sb.append("<h2>Orders</h2>\n");
        sb.append("<table class='data-table'>\n");
        sb.append("<tr><th>Symbol</th><th>Action</th><th>Type</th><th>Qty</th><th>Est. Price</th><th>Est. Cost</th><th>Status</th></tr>\n");

        for (OrderData order : data.getPlannedOrders()) {
            String actionClass = order.isBuy() ? "action-buy" : "action-sell";
            String statusClass = "bubble" + (order.getStatus().equals("FILLED") ? " bubble-success" :
                    order.getStatus().equals("PENDING") ? " bubble-pending" : "");

            sb.append("<tr>");
            sb.append("<td><strong>").append(order.getSymbol()).append("</strong></td>");
            sb.append("<td><span class='").append(actionClass).append("'>").append(order.getAction()).append("</span></td>");
            sb.append("<td><span class='bubble'>").append(order.getOrderType()).append("</span></td>");
            sb.append("<td>").append(String.format("%.0f", order.getQuantity())).append("</td>");
            sb.append("<td class='value'>").append(CURRENCY.format(order.getEstimatedPrice())).append("</td>");
            sb.append("<td class='value'>").append(CURRENCY.format(order.getEstimatedCost())).append("</td>");
            sb.append("<td><span class='").append(statusClass).append("'>").append(order.getStatus()).append("</span></td>");
            sb.append("</tr>\n");
        }

        sb.append("</table>\n");
        sb.append("</div>\n");
        return sb.toString();
    }

    private String buildWarningsSection(ReportDataCollector data) {
        return buildMessageSection("Warnings", "warning-box", data.getWarnings());
    }

    private String buildErrorsSection(ReportDataCollector data) {
        return buildMessageSection("Errors", "error-box", data.getErrors());
    }

    private String buildReasonsSection(ReportDataCollector data) {
        return buildMessageSection("Trading Reasons", "info-box", data.getReasons());
    }

    private String buildMessageSection(String title, String cssClass, List<String> messages) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='").append(cssClass).append("'>\n");
        sb.append("<h3>").append(title).append("</h3>\n");
        sb.append("<ul>\n");
        for (String msg : messages) {
            sb.append("<li>").append(escapeHtml(msg)).append("</li>\n");
        }
        sb.append("</ul>\n");
        sb.append("</div>\n");
        return sb.toString();
    }

    private String buildChartSection(ReportDataCollector data) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='section'>\n");
        sb.append("<h2>Allocation History</h2>\n");
        // Use CID reference for inline image - the image will be attached with Content-ID: allocation-chart
        sb.append("<img src='cid:allocation-chart' alt='Allocation Chart' style='max-width: 100%; height: auto;'/>\n");
        sb.append("<p style='font-size: 12px; color: #666;'><em>Allocation history over the past 30 days</em></p>\n");
        sb.append("</div>\n");
        return sb.toString();
    }

    private String buildFooter() {
        StringBuilder sb = new StringBuilder();
        sb.append("<hr>\n");
        sb.append("<p class='footer'>Generated by DSTrader - ");
        sb.append(formatDateTime(LocalDateTime.now()));
        sb.append("</p>\n");
        return sb.toString();
    }

    // HTML structure helpers

    private String docStart() {
        return "<!DOCTYPE html>\n<html>\n<head>\n<meta charset='UTF-8'>\n";
    }

    private String docEnd() {
        return "</html>\n";
    }

    private String bodyStart() {
        return "</head>\n<body>\n";
    }

    private String bodyEnd() {
        return "</body>\n";
    }

    private String cssStyles() {
        return """
                <style>
                body {
                    font-family: Arial, Helvetica, sans-serif;
                    margin: 0;
                    padding: 20px;
                    background-color: #f5f5f5;
                }
                .header {
                    padding: 20px;
                    margin-bottom: 20px;
                    border-radius: 5px;
                    color: white;
                }
                .header-success { background-color: #28a745; }
                .header-warning { background-color: #ffc107; color: #333; }
                .header-error { background-color: #dc3545; }
                .header-info { background-color: #17a2b8; }
                .header-ok { background-color: #6c757d; }
                .header h1 { margin: 0 0 10px 0; }
                .header p { margin: 5px 0; }
                .header-minimal {
                    display: flex;
                    justify-content: space-between;
                    align-items: center;
                    padding: 10px 15px;
                    background: #f8f9fa;
                    border-bottom: 1px solid #ddd;
                    margin-bottom: 0;
                }
                .header-minimal .title {
                    font-size: 14px;
                    font-weight: bold;
                    color: #333;
                }
                .header-minimal .time {
                    font-size: 12px;
                    color: #666;
                }
                .highlights-bar {
                    width: 100%;
                    border-collapse: collapse;
                    margin-bottom: 20px;
                    border-radius: 0 0 8px 8px;
                    box-shadow: 0 2px 4px rgba(0,0,0,0.1);
                }
                .highlights-bar td {
                    padding: 15px 10px;
                    text-align: center;
                    border-right: 1px solid rgba(255,255,255,0.2);
                }
                .highlights-bar td:last-child {
                    border-right: none;
                }
                .bar-ok {
                    background: linear-gradient(135deg, #1e7e34 0%, #218838 100%);
                }
                .bar-warning {
                    background: linear-gradient(135deg, #c45c00 0%, #d97000 100%);
                }
                .bar-error {
                    background: linear-gradient(135deg, #921b1b 0%, #b02a2a 100%);
                }
                .highlight-status {
                    font-size: 28px;
                }
                .highlight-name {
                    font-size: 16px;
                }
                .highlight-value {
                    font-size: 24px;
                    font-weight: bold;
                    color: #fff;
                    margin-bottom: 5px;
                }
                .highlight-label {
                    font-size: 11px;
                    color: rgba(255,255,255,0.7);
                    text-transform: uppercase;
                    letter-spacing: 1px;
                }
                .highlight-ok {
                    color: #2ecc71;
                }
                .highlight-warning {
                    color: #f39c12;
                }
                .highlight-alert {
                    color: #e74c3c;
                }
                .highlight-change {
                    font-size: 13px;
                    font-weight: bold;
                    margin-top: 3px;
                }
                .highlight-change-up {
                    color: #90EE90;
                }
                .highlight-change-down {
                    color: #FFB6C1;
                }
                .previous-run-info {
                    text-align: center;
                    color: rgba(255,255,255,0.6);
                    font-size: 11px;
                    margin-top: -10px;
                    margin-bottom: 15px;
                    background: transparent;
                }
                .section {
                    background: white;
                    padding: 15px;
                    margin-bottom: 15px;
                    border-radius: 5px;
                    box-shadow: 0 1px 3px rgba(0,0,0,0.1);
                }
                .section h2 {
                    margin-top: 0;
                    color: #333;
                    border-bottom: 2px solid #eee;
                    padding-bottom: 10px;
                }
                table {
                    width: 100%;
                    border-collapse: collapse;
                }
                .summary-table td {
                    padding: 8px;
                    border-bottom: 1px solid #eee;
                }
                .summary-table td:first-child {
                    font-weight: bold;
                    width: 60%;
                }
                .data-table th, .data-table td {
                    padding: 10px;
                    text-align: left;
                    border-bottom: 1px solid #ddd;
                }
                .data-table th {
                    background-color: #34495e;
                    color: white;
                }
                .data-table tr:hover {
                    background-color: #f9f9f9;
                }
                .value {
                    text-align: right;
                    font-family: monospace;
                }
                .status-ok {
                    color: #28a745;
                    font-weight: bold;
                }
                .status-alert {
                    color: #dc3545;
                    font-weight: bold;
                }
                .action-buy {
                    background-color: #28a745;
                    color: white;
                    font-weight: bold;
                    padding: 4px 12px;
                    border-radius: 15px;
                    display: inline-block;
                }
                .action-sell {
                    background-color: #dc3545;
                    color: white;
                    font-weight: bold;
                    padding: 4px 12px;
                    border-radius: 15px;
                    display: inline-block;
                }
                .bubble {
                    background-color: #6c757d;
                    color: white;
                    padding: 4px 10px;
                    border-radius: 12px;
                    display: inline-block;
                    font-size: 12px;
                }
                .bubble-success {
                    background-color: #28a745;
                }
                .bubble-pending {
                    background-color: #ffc107;
                    color: #333;
                }
                .diff-up {
                    color: #28a745;
                    font-weight: bold;
                }
                .diff-down {
                    color: #dc3545;
                    font-weight: bold;
                }
                .diff-neutral {
                    color: #6c757d;
                }
                .warning-box {
                    background-color: #fff3cd;
                    border: 1px solid #ffc107;
                    border-radius: 5px;
                    padding: 15px;
                    margin-bottom: 15px;
                }
                .error-box {
                    background-color: #f8d7da;
                    border: 1px solid #f5c6cb;
                    border-radius: 5px;
                    padding: 15px;
                    margin-bottom: 15px;
                }
                .info-box {
                    background-color: #d1ecf1;
                    border: 1px solid #bee5eb;
                    border-radius: 5px;
                    padding: 15px;
                    margin-bottom: 15px;
                }
                .warning-box h3, .error-box h3, .info-box h3 {
                    margin-top: 0;
                }
                .footer {
                    color: #666;
                    font-size: 12px;
                    text-align: center;
                }
                hr {
                    border: none;
                    border-top: 1px solid #ddd;
                    margin: 20px 0;
                }
                .charts-grid {
                    width: 100%;
                    border-collapse: separate;
                    border-spacing: 10px;
                }
                .chart-cell {
                    width: 50%;
                    vertical-align: top;
                    padding: 5px;
                }
                </style>
                """;
    }

    // Utility methods

    private String getStatusClass(ReportDataCollector data) {
        if (data.hasErrors()) return "header-error";
        if (data.hasWarnings()) return "header-warning";
        if (data.isNeededUpdate()) return "header-success";
        return "header-ok";
    }

    private String getStockStatus(StockAllocationData stock) {
        if (stock.isWithinBand()) return "OK";
        if (stock.isAboveMax()) return "ABOVE ↑";
        if (stock.isBelowMin()) return "BELOW ↓";
        return "CHECK";
    }

    private String formatPercent(double value) {
        return PERCENT.format(value);
    }

    private String formatDateTime(LocalDateTime dt) {
        return dt != null ? dt.format(DATE_TIME_FMT) : "N/A";
    }

    private String nullSafe(String s) {
        return s != null ? s : "N/A";
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
