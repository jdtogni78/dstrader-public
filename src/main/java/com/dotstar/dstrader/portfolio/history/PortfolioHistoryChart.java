package com.dotstar.dstrader.portfolio.history;

import javax.swing.*;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.data.category.DefaultCategoryDataset;

import java.awt.*;
import java.io.Serial;
import java.time.LocalDate;

public class PortfolioHistoryChart extends JFrame {

    @Serial
    private static final long serialVersionUID = 1L;
    private final PortfolioHistory history;

    public PortfolioHistoryChart(PortfolioHistory history) {
        super("Portfolio History Chart");
        this.history = history;

        DefaultCategoryDataset marketValueDataset = createMarketValueDataset();
        JFreeChart marketValueChart = ChartFactory.createLineChart(
                "Market Value", "Date", "$", marketValueDataset);
        ChartPanel marketValuePanel = new ChartPanel(marketValueChart);

        DefaultCategoryDataset targetDataset = createTargetDataset();
        JFreeChart targetChart = ChartFactory.createLineChart(
                "Target", "Date", "Target", targetDataset);
        ChartPanel targetPanel = new ChartPanel(targetChart);

        Container contentPane = getContentPane();
        contentPane.setLayout(new BoxLayout(contentPane, BoxLayout.Y_AXIS));
        contentPane.add(marketValuePanel);
        contentPane.add(targetPanel);

        Portfolio p=history.getData().entrySet().iterator().next().getValue();
        p.getStocks().forEach(stockInfo -> {
            DefaultCategoryDataset dataset = createStockDataset(stockInfo.getSymbol());
            JFreeChart chart = ChartFactory.createLineChart(
                    stockInfo.getSymbol(), "Date", "Market Value", dataset);
            ChartPanel panel = new ChartPanel(chart);
            contentPane.add(panel);
        });

    }

    private DefaultCategoryDataset createStockDataset(String symbol) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        history.getData().forEach((localDate, portfolio) -> {
            StockInfo stockInfo = portfolio.getStockInfoBySymbol(symbol);
            dataset.addValue(stockInfo.getMarketValue(), symbol, PortfolioUtils.dateFormatter.format(localDate));
        });

        return dataset;
    }

    private DefaultCategoryDataset createMarketValueDataset() {
        String series1 = "Market Value";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        history.getData().forEach((localDate, portfolio) -> {
            portfolio.printBasics();
            dataset.addValue(portfolio.getTotalMarketValue(), series1, PortfolioUtils.dateFormatter.format(localDate));
        });

        return dataset;
    }

    private DefaultCategoryDataset createTargetDataset() {
        String series1 = " Target";
        String series2 = " Actual";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        history.getData().forEach((localDate, portfolio) ->
                portfolio.getStocks().forEach(stockInfo -> {
                        String symbol = stockInfo.getSymbol();
                        dataset.addValue(stockInfo.getTargetShare(), symbol+series1, PortfolioUtils.dateFormatter.format(localDate));
                        dataset.addValue(stockInfo.getCurrentShare(), symbol+series2, PortfolioUtils.dateFormatter.format(localDate));
        }));

        return dataset;
    }

    public static void main(String[] args) {
        try {
            PortfolioHistory history = new PortfolioHistory();
            LocalDate dt = LocalDate.now();

            Portfolio portfolio = Portfolio.createPortfolio("portfolio1.json");
            portfolio.setCashValue(100);

            StockInfo spxl = portfolio.getStockInfoBySymbol("SPXL");
            StockInfo iau = portfolio.getStockInfoBySymbol("IAU");
            spxl.setPosition(1);
            iau.setPosition(1);

            spxl.setPrice(100.0);
            iau.setPrice(50.0);
            portfolio.updateTotalMarketValue();
            portfolio.printBasics();
            history.put(dt, portfolio);

            dt = dt.plusDays(1);
            spxl.setPrice(120.0);
            iau.setPrice(45.0);
            portfolio.updateTotalMarketValue();
            portfolio.printBasics();
            history.put(dt, portfolio);

            SwingUtilities.invokeLater(() -> {
                PortfolioHistoryChart example = new PortfolioHistoryChart(history);
                example.setAlwaysOnTop(true);
                example.pack();
                example.setSize(1000, 800);
                example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                example.setVisible(true);
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}