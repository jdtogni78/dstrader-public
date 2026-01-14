package com.dotstar.dstrader.portfolio.report;

import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYDifferenceRenderer;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.time.Day;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.*;
import java.util.List;

/**
 * Generates time-series charts showing stock allocation vs trading bands.
 * Creates PNG images suitable for email attachment.
 */
public class AllocationBandChartGenerator {
    private static final Logger log = LogManager.getLogger("AllocationBandChartGenerator");

    // Colors for chart elements
    private static final Color BAND_FILL_COLOR = new Color(200, 230, 200, 100);  // Light green, semi-transparent
    private static final Color BAND_STROKE_COLOR = new Color(100, 150, 100);      // Dark green for band borders
    private static final Color IN_BAND_COLOR = new Color(34, 139, 34);            // Forest green
    private static final Color OUT_OF_BAND_COLOR = new Color(220, 20, 60);        // Crimson red
    private static final Color TARGET_LINE_COLOR = new Color(0, 0, 0, 128);       // Semi-transparent black

    // Distinct colors for different stocks
    private static final Color[] STOCK_COLORS = {
            new Color(0, 119, 187),    // Blue
            new Color(220, 50, 47),    // Red
            new Color(0, 153, 136),    // Teal
            new Color(230, 159, 0),    // Orange
            new Color(204, 51, 153),   // Magenta
            new Color(86, 180, 233),   // Sky blue
            new Color(0, 158, 115),    // Green
            new Color(213, 94, 0),     // Vermillion
            new Color(128, 0, 128),    // Purple
            new Color(0, 128, 128)     // Dark teal
    };

    // Map to track color assignments per symbol
    private static final java.util.Map<String, Color> symbolColors = new java.util.HashMap<>();
    private static int colorIndex = 0;

    private PortfolioHistory history;
    private String filterTag = "|before|";  // Filter for before-trade snapshots

    public AllocationBandChartGenerator() {
        this.history = new PortfolioHistory();
    }

    public AllocationBandChartGenerator(PortfolioHistory history) {
        this.history = history;
    }

    /**
     * Add a portfolio snapshot to the history.
     */
    public void addSnapshot(LocalDateTime dateTime, Portfolio portfolio, String tag) {
        history.put(dateTime, portfolio, tag);
    }

    /**
     * Create a chart showing allocation bands for a specific stock.
     * Shows: shaded band (min-max), current allocation line, target line.
     */
    public JFreeChart createStockAllocationChart(String symbol) {
        TimeSeriesCollection bandDataset = new TimeSeriesCollection();
        TimeSeriesCollection allocationDataset = new TimeSeriesCollection();
        TimeSeriesCollection targetDataset = new TimeSeriesCollection();

        TimeSeries minSeries = new TimeSeries(symbol + " Min");
        TimeSeries maxSeries = new TimeSeries(symbol + " Max");
        TimeSeries currentSeries = new TimeSeries(symbol + " Current");
        TimeSeries targetSeries = new TimeSeries(symbol + " Target");

        // Extract data from history
        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
            LocalDateTime dt = entry.getKey();
            Day day = new Day(dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());

            for (Portfolio portfolio : entry.getValue()) {
                if (portfolio.matchTag(filterTag)) {
                    StockInfo stockInfo = findStock(portfolio, symbol);
                    if (stockInfo != null) {
                        double target = stockInfo.getTargetShare();
                        double deviation = stockInfo.getDeviationTrigger();
                        double current;
                        try {
                            current = stockInfo.getCurrentShare();
                        } catch (NoPortfolioException e) {
                            double tmv = portfolio.getTotalMarketValue();
                            current = tmv > 0 ? stockInfo.getMarketValue() / tmv : 0;
                        }

                        // Convert to percentages for display
                        minSeries.addOrUpdate(day, (target - deviation) * 100);
                        maxSeries.addOrUpdate(day, (target + deviation) * 100);
                        currentSeries.addOrUpdate(day, current * 100);
                        targetSeries.addOrUpdate(day, target * 100);
                    }
                }
            }
        }

        bandDataset.addSeries(minSeries);
        bandDataset.addSeries(maxSeries);
        allocationDataset.addSeries(currentSeries);
        targetDataset.addSeries(targetSeries);

        // Create chart
        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                symbol + " Allocation vs Trading Band",
                "Date",
                "Allocation %",
                allocationDataset,
                true,
                true,
                false
        );

        customizePlot(chart, bandDataset, allocationDataset, targetDataset);
        return chart;
    }

    /**
     * Create a combined chart showing all stocks' allocations.
     */
    public JFreeChart createAllStocksChart() {
        TimeSeriesCollection allocationDataset = new TimeSeriesCollection();
        Map<String, TimeSeries> stockSeries = new LinkedHashMap<>();

        // Collect all unique symbols
        Set<String> symbols = new LinkedHashSet<>();
        for (List<Portfolio> portfolios : history.getData().values()) {
            for (Portfolio portfolio : portfolios) {
                if (portfolio.matchTag(filterTag)) {
                    for (StockInfo stock : portfolio.getStocks()) {
                        symbols.add(stock.getSymbol());
                    }
                }
            }
        }

        // Create series for each symbol
        for (String symbol : symbols) {
            stockSeries.put(symbol, new TimeSeries(symbol));
        }

        // Populate data
        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
            LocalDateTime dt = entry.getKey();
            Day day = new Day(dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());

            for (Portfolio portfolio : entry.getValue()) {
                if (portfolio.matchTag(filterTag)) {
                    for (StockInfo stock : portfolio.getStocks()) {
                        TimeSeries series = stockSeries.get(stock.getSymbol());
                        if (series != null) {
                            double current;
                            try {
                                current = stock.getCurrentShare();
                            } catch (NoPortfolioException e) {
                                double tmv = portfolio.getTotalMarketValue();
                                current = tmv > 0 ? stock.getMarketValue() / tmv : 0;
                            }
                            series.addOrUpdate(day, current * 100);
                        }
                    }
                }
            }
        }

        // Add all series to dataset
        for (TimeSeries series : stockSeries.values()) {
            if (series.getItemCount() > 0) {
                allocationDataset.addSeries(series);
            }
        }

        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                "Portfolio Allocation Over Time",
                "Date",
                "Allocation %",
                allocationDataset,
                true,
                true,
                false
        );

        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(Color.WHITE);
        plot.setDomainGridlinePaint(Color.LIGHT_GRAY);
        plot.setRangeGridlinePaint(Color.LIGHT_GRAY);

        formatDateAxis(plot);

        return chart;
    }

    /**
     * Create a chart showing allocation with trading bands for all stocks.
     * Each stock gets its own subplot showing current vs band.
     */
    public JFreeChart createBandComparisonChart() {
        TimeSeriesCollection dataset = new TimeSeriesCollection();

        // Get latest portfolio to extract band info
        Portfolio latestPortfolio = getLatestPortfolio();
        if (latestPortfolio == null) {
            return createEmptyChart("No data available");
        }

        for (StockInfo stock : latestPortfolio.getStocks()) {
            String symbol = stock.getSymbol();
            TimeSeries series = new TimeSeries(symbol);

            for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
                LocalDateTime dt = entry.getKey();
                Day day = new Day(dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());

                for (Portfolio portfolio : entry.getValue()) {
                    if (portfolio.matchTag(filterTag)) {
                        StockInfo si = findStock(portfolio, symbol);
                        if (si != null) {
                            double current;
                            try {
                                current = si.getCurrentShare();
                            } catch (NoPortfolioException e) {
                                double tmv = portfolio.getTotalMarketValue();
                                current = tmv > 0 ? si.getMarketValue() / tmv : 0;
                            }
                            // Normalize: 0 = at target, positive = above, negative = below
                            double deviation = (current - si.getTargetShare()) / si.getDeviationTrigger();
                            series.addOrUpdate(day, deviation);
                        }
                    }
                }
            }

            if (series.getItemCount() > 0) {
                dataset.addSeries(series);
            }
        }

        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                "Allocation Deviation from Target",
                "Date",
                "Deviation (±1 = band edge)",
                dataset,
                true,
                true,
                false
        );

        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(Color.WHITE);

        // Add reference lines at ±1 (band edges)
        plot.setRangeGridlinePaint(Color.LIGHT_GRAY);

        NumberAxis rangeAxis = (NumberAxis) plot.getRangeAxis();
        rangeAxis.setAutoRangeIncludesZero(true);

        formatDateAxis(plot);

        return chart;
    }

    /**
     * Save chart as PNG file.
     */
    public void saveAsPng(JFreeChart chart, String filePath, int width, int height) throws IOException {
        File file = new File(filePath);
        file.getParentFile().mkdirs();
        ChartUtils.saveChartAsPNG(file, chart, width, height);
        log.info("Saved chart to: " + filePath);
    }

    /**
     * Generate and save a complete allocation report chart.
     */
    public String generateReportChart(String outputPath, String accountName) throws IOException {
        String fileName = outputPath + "/allocation-chart-" + accountName + ".png";

        JFreeChart chart;
        if (history.getData().isEmpty()) {
            chart = createEmptyChart("No historical data available for " + accountName);
        } else {
            chart = createAllStocksChart();
        }

        saveAsPng(chart, fileName, 800, 400);
        return fileName;
    }

    // Helper methods

    private void customizePlot(JFreeChart chart, TimeSeriesCollection bandDataset,
                               TimeSeriesCollection allocationDataset,
                               TimeSeriesCollection targetDataset) {
        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(Color.WHITE);
        plot.setDomainGridlinePaint(Color.LIGHT_GRAY);
        plot.setRangeGridlinePaint(Color.LIGHT_GRAY);

        // Renderer for the shaded band area (between min and max)
        XYDifferenceRenderer bandRenderer = new XYDifferenceRenderer(
                BAND_FILL_COLOR, BAND_FILL_COLOR, false);
        bandRenderer.setSeriesPaint(0, BAND_STROKE_COLOR);
        bandRenderer.setSeriesPaint(1, BAND_STROKE_COLOR);
        bandRenderer.setSeriesStroke(0, new BasicStroke(1.0f));
        bandRenderer.setSeriesStroke(1, new BasicStroke(1.0f));

        // Renderer for current allocation line
        XYLineAndShapeRenderer allocationRenderer = new XYLineAndShapeRenderer(true, true);
        allocationRenderer.setSeriesPaint(0, IN_BAND_COLOR);
        allocationRenderer.setSeriesStroke(0, new BasicStroke(2.0f));

        // Renderer for target line (dashed)
        XYLineAndShapeRenderer targetRenderer = new XYLineAndShapeRenderer(true, false);
        targetRenderer.setSeriesPaint(0, TARGET_LINE_COLOR);
        targetRenderer.setSeriesStroke(0, new BasicStroke(
                1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{5.0f}, 0.0f));

        // Set datasets and renderers
        plot.setDataset(0, bandDataset);
        plot.setRenderer(0, bandRenderer);

        plot.setDataset(1, allocationDataset);
        plot.setRenderer(1, allocationRenderer);

        plot.setDataset(2, targetDataset);
        plot.setRenderer(2, targetRenderer);

        formatDateAxis(plot);
    }

    private void formatDateAxis(XYPlot plot) {
        DateAxis dateAxis = (DateAxis) plot.getDomainAxis();
        dateAxis.setDateFormatOverride(new SimpleDateFormat("MM/dd"));
        dateAxis.setVerticalTickLabels(true);
    }

    private StockInfo findStock(Portfolio portfolio, String symbol) {
        for (StockInfo stock : portfolio.getStocks()) {
            if (stock.getSymbol().equals(symbol)) {
                return stock;
            }
        }
        return null;
    }

    private Portfolio getLatestPortfolio() {
        LocalDateTime latest = null;
        Portfolio result = null;

        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
            for (Portfolio portfolio : entry.getValue()) {
                if (portfolio.matchTag(filterTag)) {
                    if (latest == null || entry.getKey().isAfter(latest)) {
                        latest = entry.getKey();
                        result = portfolio;
                    }
                }
            }
        }
        return result;
    }

    private JFreeChart createEmptyChart(String message) {
        TimeSeries empty = new TimeSeries("No Data");
        TimeSeriesCollection dataset = new TimeSeriesCollection(empty);

        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                message,
                "Date",
                "Allocation %",
                dataset,
                false,
                false,
                false
        );

        chart.getXYPlot().setBackgroundPaint(Color.WHITE);
        return chart;
    }

    public void setFilterTag(String tag) {
        this.filterTag = tag;
    }

    public PortfolioHistory getHistory() {
        return history;
    }

    /**
     * Get a consistent color for a stock symbol.
     */
    private Color getColorForSymbol(String symbol) {
        if (!symbolColors.containsKey(symbol)) {
            symbolColors.put(symbol, STOCK_COLORS[colorIndex % STOCK_COLORS.length]);
            colorIndex++;
        }
        return symbolColors.get(symbol);
    }

    /**
     * Create a chart for a specific stock using allocation history from RunState.
     * Shows current allocation line with shaded min/max bands.
     */
    public JFreeChart createStockChartFromHistory(String symbol, List<AllocationSnapshot> allocationHistory) {
        TimeSeriesCollection bandDataset = new TimeSeriesCollection();
        TimeSeriesCollection allocationDataset = new TimeSeriesCollection();
        TimeSeriesCollection targetDataset = new TimeSeriesCollection();

        TimeSeries minSeries = new TimeSeries("Min");
        TimeSeries maxSeries = new TimeSeries("Max");
        TimeSeries currentSeries = new TimeSeries("Current");
        TimeSeries targetSeries = new TimeSeries("Target");

        if (allocationHistory != null) {
            // Sort by date
            List<AllocationSnapshot> sortedHistory = new ArrayList<>(allocationHistory);
            sortedHistory.sort((a, b) -> a.getDate().compareTo(b.getDate()));

            for (AllocationSnapshot snapshot : sortedHistory) {
                AllocationSnapshot.StockSnapshot stockData = snapshot.getStocks().get(symbol);
                if (stockData != null) {
                    try {
                        LocalDateTime dt = java.time.LocalDate.parse(snapshot.getDate(),
                                PortfolioUtils.dateDashFormatter).atStartOfDay();
                        Day day = new Day(dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());

                        // Convert to percentages
                        minSeries.addOrUpdate(day, stockData.getMinShare() * 100);
                        maxSeries.addOrUpdate(day, stockData.getMaxShare() * 100);
                        currentSeries.addOrUpdate(day, stockData.getCurrentShare() * 100);
                        targetSeries.addOrUpdate(day, stockData.getTargetShare() * 100);
                    } catch (Exception e) {
                        log.debug("Error parsing date: " + snapshot.getDate());
                    }
                }
            }
        }

        bandDataset.addSeries(minSeries);
        bandDataset.addSeries(maxSeries);
        allocationDataset.addSeries(currentSeries);
        targetDataset.addSeries(targetSeries);

        // Create chart
        JFreeChart chart = ChartFactory.createTimeSeriesChart(
                symbol + " Allocation",
                "",
                "%",
                allocationDataset,
                true,
                true,
                false
        );

        // Customize with symbol-specific color
        Color stockColor = getColorForSymbol(symbol);
        customizePlotWithColor(chart, bandDataset, allocationDataset, targetDataset, stockColor);
        chart.setBackgroundPaint(Color.WHITE);

        return chart;
    }

    private void customizePlotWithColor(JFreeChart chart, TimeSeriesCollection bandDataset,
                                        TimeSeriesCollection allocationDataset,
                                        TimeSeriesCollection targetDataset, Color stockColor) {
        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(Color.WHITE);
        plot.setDomainGridlinePaint(Color.LIGHT_GRAY);
        plot.setRangeGridlinePaint(Color.LIGHT_GRAY);

        // Renderer for the shaded band area (between min and max)
        XYDifferenceRenderer bandRenderer = new XYDifferenceRenderer(
                BAND_FILL_COLOR, BAND_FILL_COLOR, false);
        bandRenderer.setSeriesPaint(0, BAND_STROKE_COLOR);
        bandRenderer.setSeriesPaint(1, BAND_STROKE_COLOR);
        bandRenderer.setSeriesStroke(0, new BasicStroke(1.0f));
        bandRenderer.setSeriesStroke(1, new BasicStroke(1.0f));

        // Renderer for current allocation line - use stock-specific color
        XYLineAndShapeRenderer allocationRenderer = new XYLineAndShapeRenderer(true, true);
        allocationRenderer.setSeriesPaint(0, stockColor);
        allocationRenderer.setSeriesStroke(0, new BasicStroke(2.5f));

        // Renderer for target line (dashed, same color but lighter)
        XYLineAndShapeRenderer targetRenderer = new XYLineAndShapeRenderer(true, false);
        Color targetColor = new Color(stockColor.getRed(), stockColor.getGreen(), stockColor.getBlue(), 128);
        targetRenderer.setSeriesPaint(0, targetColor);
        targetRenderer.setSeriesStroke(0, new BasicStroke(
                1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{5.0f}, 0.0f));

        // Set datasets and renderers
        plot.setDataset(0, bandDataset);
        plot.setRenderer(0, bandRenderer);

        plot.setDataset(1, allocationDataset);
        plot.setRenderer(1, allocationRenderer);

        plot.setDataset(2, targetDataset);
        plot.setRenderer(2, targetRenderer);

        formatDateAxis(plot);
    }
}
