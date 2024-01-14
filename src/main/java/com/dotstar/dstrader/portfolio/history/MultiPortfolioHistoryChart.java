package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import org.apache.logging.log4j.Level;
import org.jetbrains.annotations.Nullable;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.renderer.AbstractRenderer;
import org.jfree.data.time.Day;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;
import org.jfree.data.xy.XYDataset;

import javax.swing.*;
import java.awt.*;
import java.io.Serial;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class MultiPortfolioHistoryChart extends JFrame {

    @Serial
    private static final long serialVersionUID = 1L;
    private final List<PortfolioManager> portfolioManagers;

    public MultiPortfolioHistoryChart(List<PortfolioManager> portfolioManagers, String title, String tag, Dimension size) {
        super("Portfolio History Chart");
        this.portfolioManagers = portfolioManagers;

        TimeSeriesCollection dataset = new TimeSeriesCollection();
        Function<Portfolio, Double> mvSupplier = (Portfolio portfolio) -> portfolio.getTotalMarketValue();
        createDataset(tag, null, false, mvSupplier, dataset);

        String subtitle = "Value";
        JFreeChart marketValueChart = ChartFactory.createTimeSeriesChart(
                title + " - " + subtitle, "Date", "$", dataset);
        ((AbstractRenderer) marketValueChart.getXYPlot().getRenderer()).setDefaultLegendShape(new Rectangle(30,30));
        ChartPanel marketValuePanel =
            new ChartPanel(marketValueChart, size.width, size.height, size.width, size.height, size.width, size.height,
                    true, true, true, true, true, true);
        // get amount of items in dataset
        PortfolioHistoryChart.formatLabels(marketValueChart);

        Container contentPane = getContentPane();
        contentPane.setLayout(new BoxLayout(contentPane, BoxLayout.Y_AXIS));
        contentPane.add(marketValuePanel);

//        XYDataset relativeDataset = createMarketValueDataset(tag, true);
//        JFreeChart relativeChart = ChartFactory.createTimeSeriesChart(
//                title + " - Relative Market Value", "Date", "$", relativeDataset);
//        ChartPanel relativePanel =
//                new ChartPanel(relativeChart, size.width, size.height, size.width, size.height, size.width, size.height,
//                        true, true, true, true, true, true);
//        PortfolioHistoryChart.formatLabels(relativeChart);

//        contentPane.add(relativePanel);
    }

    private void createStockDataset(String tag, String symbol, boolean normalize, TimeSeriesCollection dataset) {
        Function<Portfolio, Double> cashSupplier = (Portfolio portfolio) -> getStockValue(symbol, portfolio);
        createDataset(tag, symbol, normalize, cashSupplier, dataset);
    }

    private double getStockValue(String symbol, Portfolio portfolio) {
        try {
            StockInfo stockInfo = portfolio.getStockInfoBySymbol(symbol);
            return stockInfo == null? 0.0: stockInfo.getMarketValue();
        } catch (MissingSymbolException e) {
            e.printStackTrace();
        }
        return 0.0;
    }


    private XYDataset createDataset(String tag, String title, boolean normalize, Function<Portfolio, Double> func, TimeSeriesCollection dataset) {
        double first = 0;

        for (PortfolioManager portfolioManager : portfolioManagers) {
            HistoryManager history = portfolioManager.getHistoryManager();
            for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getHistory().getData().entrySet()) {
                for (Portfolio portfolio : entry.getValue()) {
                    String name = getPortfolioName(portfolioManager) + (title != null? " - " + title : "");
                    TimeSeries series = findSeries(dataset, name);
                    if (portfolio.matchTag(tag)) {
                        if (first == 0) {
                            first = func.apply(portfolio);
                        }
                        portfolio.printBasics(Level.DEBUG);
                        LocalDateTime dt = portfolio.getRunState().getProcessingDateTime();
                        Day day = new Day(dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());
                        series.add(day,func.apply(portfolio) / (normalize ? first : 1));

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
        }

        return dataset;
    }

    private TimeSeries findSeries(TimeSeriesCollection dataset, String name) {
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

    private String getPortfolioName(PortfolioManager portfolioManager) {
        String name = portfolioManager.getPortfolio().getNickName();
        if (name == null) name = portfolioManager.getPortfolio().getName();
        if (name == null && portfolioManager.getFileName() != null) {
            name = portfolioManager.getFileName().replaceAll("portfolio", "");
        }
        return name;
    }
}