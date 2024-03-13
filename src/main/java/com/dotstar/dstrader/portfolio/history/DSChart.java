package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import org.apache.logging.log4j.util.TriConsumer;
import org.jetbrains.annotations.NotNull;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.DateTickUnit;
import org.jfree.chart.axis.DateTickUnitType;
import org.jfree.chart.renderer.AbstractRenderer;
import org.jfree.data.time.Day;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;

import javax.swing.*;
import java.awt.*;
import java.io.Serial;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class DSChart extends JFrame {

    @Serial
    private static final long serialVersionUID = 1L;

    public DSChart(String name) {
        super(name);
        createMainPanel();
    }

    public void createMainPanel() {
        Container contentPane = getContentPane();
        contentPane.setLayout(new BoxLayout(contentPane, BoxLayout.Y_AXIS));
    }

    public void marketValueChart(List<PortfolioManager> portfolioManagers, String title, String tag, Dimension size) {
        Function<Portfolio, Double> mvSupplier = (Portfolio portfolio) -> portfolio.getTotalMarketValue();
        TimeSeriesCollection dataset = new TimeSeriesCollection();
        addMarketValueSeries(portfolioManagers, tag, null, false, mvSupplier, dataset);
        createTSChart(title + " - Value", "Date", "$", size, dataset);
    }

    public void historyChart(PortfolioHistory history, String tag) throws NoPortfolioException {
        TimeSeriesCollection stockDS = new TimeSeriesCollection();
        TimeSeriesCollection marketDS = new TimeSeriesCollection();
        TimeSeriesCollection targetDS = new TimeSeriesCollection();

        TriConsumer<TimeSeriesCollection, Day, Portfolio> portMV = (TimeSeriesCollection ds, Day day, Portfolio portfolio) -> {
            findSeries(ds, portfolio.getName()).add(day, portfolio.getTotalMarketValue());
        };
        TriConsumer<TimeSeriesCollection, Day, StockInfo> stockCurrent = (TimeSeriesCollection ds, Day day, StockInfo si) -> {
            findSeries(ds, si.getSymbol()).add(day, si.getMarketValue());
        };
        TriConsumer<TimeSeriesCollection, Day, StockInfo> stockShares = (TimeSeriesCollection ds, Day day, StockInfo si) -> {
            try {
                findSeries(ds, si.getSymbol()).add(day, si.getCurrentShare());
            } catch (NoPortfolioException e) {
                throw new RuntimeException(e);
            }
        };
        TriConsumer<TimeSeriesCollection, Day, StockInfo> stockMaxTarget = (TimeSeriesCollection ds, Day day, StockInfo si) -> {
            findSeries(ds, si.getSymbol()).add(day, si.getTargetShare() + si.getDeviationTrigger());
        };
        TriConsumer<TimeSeriesCollection, Day, StockInfo> stockMinTarget = (TimeSeriesCollection ds, Day day, StockInfo si) -> {
            findSeries(ds, si.getSymbol()).add(day, si.getTargetShare() - si.getDeviationTrigger());
        };
        createStockDataset(history, tag, marketDS, portMV, null);
        createStockDataset(history, tag, stockDS, null, stockCurrent);
        createStockDataset(history, tag, targetDS, null, stockShares);
        createStockDataset(history, tag, targetDS, null, stockMaxTarget);
        createStockDataset(history, tag, targetDS, null, stockMinTarget);

        Dimension size = new Dimension(5000, 768);
        createTSChart("Market Value", "Date", "$", size, marketDS);
        createTSChart("Target", "Date", "Target", size, targetDS);
        createTSChart("Stock Market Value", "Date", "$", size, stockDS);
    }

    public void marketValueChart(PortfolioHistory history, String tag) {
        TimeSeriesCollection marketDS = new TimeSeriesCollection();

        TriConsumer<TimeSeriesCollection, Day, Portfolio> portMV = (TimeSeriesCollection ds, Day day, Portfolio portfolio) -> {
            findSeries(ds, portfolio.getName()).add(day, portfolio.getTotalMarketValue());
        };
        createStockDataset(history, tag, marketDS, portMV, null);

        Dimension size = new Dimension(5000, 768);
        createTSChart("Market Value", "Date", "$", size, marketDS);
    }

    public void regressionChart(String title, double slope, double intersect, LocalDate start, LocalDate end, Dimension size) {
        TimeSeriesCollection dataset = new TimeSeriesCollection();
        dataset.addSeries(createRegressionSeries(title, slope, intersect, start, end));
        createTSChart(title + " - Value", "Date", "$", size, dataset);
    }

    public ChartPanel createTSChart(String title, String xName, String yName, Dimension size, TimeSeriesCollection dataset) {
        JFreeChart tsChart = ChartFactory.createTimeSeriesChart(
                title, xName, yName, dataset);
        ((AbstractRenderer) tsChart.getXYPlot().getRenderer())
                .setDefaultLegendShape(new Rectangle(30,30));

        ChartPanel chartPanel =
            new ChartPanel(tsChart,
                    size.width, size.height, size.width, size.height, size.width, size.height,
                    true, true, true, true, true, true);

        // get amount of items in dataset
        formatLabels(tsChart);

        getContentPane().add(chartPanel);
        return chartPanel;
    }

    static void formatLabels(JFreeChart chart) {
        DateAxis dateAxis = (DateAxis) chart.getXYPlot().getDomainAxis();
//
//        // Set a custom date tick unit (e.g., one tick per day)
        dateAxis.setVerticalTickLabels(true);
        dateAxis.setDateFormatOverride(new SimpleDateFormat("yyyy-MM-dd"));

        // make 20 ticks
        int itemCount = chart.getXYPlot().getDataset().getItemCount(0);
        int max = Math.max(1, itemCount/20);
        System.out.println("max = " + max);
        dateAxis.setTickUnit(new DateTickUnit(DateTickUnitType.DAY, max));
    }

    @NotNull
    public TimeSeries createRegressionSeries(String title, double slope, double intersect, LocalDate start, LocalDate end) {
        TimeSeries s1 = new TimeSeries("Linear Regression of " + title);

        // y = m x + b
        // y = slope * x + intersect
        // x is epoch time
        double yStart = slope * start.toEpochDay() + intersect;
        double yEnd = slope * end.toEpochDay() + intersect;

        s1.add(new Day(start.getDayOfMonth(), start.getMonthValue(), start.getYear()), yStart);
        s1.add(new Day(end.getDayOfMonth(), end.getMonthValue(), end.getYear()), yEnd);
        return s1;
    }

    public double getStockValue(String symbol, Portfolio portfolio) {
        try {
            StockInfo stockInfo = portfolio.getStockInfoBySymbol(symbol);
            return stockInfo == null? 0.0: stockInfo.getMarketValue();
        } catch (MissingSymbolException e) {
            e.printStackTrace();
        }
        return 0.0;
    }

    public TimeSeriesCollection addMarketValueSeries(List<PortfolioManager> portfolioManagers, String tag, String title, boolean normalize, Function<Portfolio, Double> func, TimeSeriesCollection dataset) {
        double first = 0;

        for (PortfolioManager portfolioManager : portfolioManagers) {
            first = addValueSeries(tag, title, normalize, func, dataset, portfolioManager, first);
        }

        return dataset;
    }


    public void createStockDataset(PortfolioHistory history, String tag, TimeSeriesCollection ds,
                                   TriConsumer<TimeSeriesCollection, Day, Portfolio> portLevelFunc,
                                   TriConsumer<TimeSeriesCollection, Day, StockInfo> stockLevelFunc) {
        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
            LocalDateTime dt = entry.getKey();
            Day day = new Day(dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());

            for (Portfolio portfolio : entry.getValue()) {
                if (portfolio.matchTag(tag)) {
                    if (portLevelFunc != null) portLevelFunc.accept(ds, day, portfolio);

                    for (StockInfo stockInfo : portfolio.getStocks()) {
                        if (stockLevelFunc != null) stockLevelFunc.accept(ds, day, stockInfo);
                    }
                }
            }
        }
    }

    private double addValueSeries(String tag, String title, boolean normalize, Function<Portfolio, Double> func, TimeSeriesCollection dataset, PortfolioManager portfolioManager, double first) {
        SimulatedHistoryManager history = new RebalanceHistoryManager(portfolioManager);
        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getHistory().getData().entrySet()) {
            LocalDateTime dt = entry.getKey();
            Day day = new Day(dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());

            for (Portfolio portfolio : entry.getValue()) {
                String name = getPortfolioName(portfolioManager) + (title != null? " - " + title : "");
                TimeSeries series = findSeries(dataset, name);
                if (portfolio.matchTag(tag)) {
                    if (first == 0) {
                        first = func.apply(portfolio);
                    }
//                    portfolio.printBasics(Level.DEBUG);
                    series.add(day, func.apply(portfolio) / (normalize ? first : 1));

                    if (portfolio.matchTag("plotCash")) {
                        TimeSeries cashSeries = findSeries(dataset, name + " - Cash");
                        cashSeries.add(day, portfolio.getCashValue() / (normalize ? first : 1));
                    }
                    for (StockInfo stockInfo : portfolio.getStocks()) {
                        String symbol = stockInfo.getSymbol();
                        if (portfolio.matchTag(symbol)) {
                            getStockValue(symbol, portfolio);
                        }
                    }
                }
            }
        }
        return first;
    }

    public TimeSeries findSeries(TimeSeriesCollection dataset, String name) {
        TimeSeries series = null;
        for (int i = 0; i < dataset.getSeriesCount(); i++) {
            if (dataset.getSeries(i).getKey().equals(name)) {
                series = dataset.getSeries(i);
                break;
            }
        }
        if (series == null) {
            System.out.println("Addding series " + name);
            series = new TimeSeries(name);
            dataset.addSeries(series);
        }
        return series;
    }

    public String getPortfolioName(PortfolioManager portfolioManager) {
        String name = portfolioManager.getPortfolio().getNickName();
        if (name == null) name = portfolioManager.getPortfolio().getName();
        if (name == null && portfolioManager.getFileName() != null) {
            name = portfolioManager.getFileName().replaceAll("portfolio", "");
        }
        return name;
    }
}