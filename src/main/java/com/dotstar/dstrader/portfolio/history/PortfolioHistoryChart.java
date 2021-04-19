package com.dotstar.dstrader.portfolio.history;

import javax.swing.*;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import org.apache.log4j.Level;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.CategoryLabelPositions;
import org.jfree.data.category.DefaultCategoryDataset;

import java.awt.*;
import java.io.Serial;
import java.time.LocalDate;
import java.util.Map;

public class PortfolioHistoryChart extends JFrame {

    @Serial
    private static final long serialVersionUID = 1L;
    private final PortfolioHistory history;

    public PortfolioHistoryChart(PortfolioHistory history) throws Exception {
        super("Portfolio History Chart");
        this.history = history;

        DefaultCategoryDataset marketValueDataset = createMarketValueDataset();
        JFreeChart marketValueChart = ChartFactory.createLineChart(
                "Market Value", "Date", "$", marketValueDataset);
        ChartPanel marketValuePanel = new ChartPanel(marketValueChart);
        formatLabels(marketValueChart);
        CategoryAxis axis;

        DefaultCategoryDataset targetDataset = createTargetDataset();
        JFreeChart targetChart = ChartFactory.createLineChart(
                "Target", "Date", "Target", targetDataset);
        ChartPanel targetPanel = new ChartPanel(targetChart);
        formatLabels(targetChart);

        Container contentPane = getContentPane();
        contentPane.setLayout(new BoxLayout(contentPane, BoxLayout.Y_AXIS));
        contentPane.add(marketValuePanel);
        contentPane.add(targetPanel);

        DefaultCategoryDataset stockMarketValueDataset = createStockDataset();
        JFreeChart chart = ChartFactory.createLineChart(
                "Market Value", "Date", "Market Value", stockMarketValueDataset);
        ChartPanel smvPanel = new ChartPanel(chart);
        formatLabels(chart);
        contentPane.add(smvPanel);
    }

    private void formatLabels(JFreeChart chart) {
        CategoryAxis axis = chart.getCategoryPlot().getDomainAxis();
        axis.setCategoryLabelPositions(CategoryLabelPositions.UP_45);
        //axis.setMaximumCategoryLabelWidthRatio(1.0f);
    }

    private DefaultCategoryDataset createStockDataset() {
        String series1 = "Market Value";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (Map.Entry<LocalDate, Portfolio> entry : history.getData().entrySet()) {
            LocalDate localDate = entry.getKey();
            Portfolio portfolio = entry.getValue();
            for (StockInfo stockInfo : portfolio.getStocks()) {
                String symbol = stockInfo.getSymbol();
                dataset.addValue(stockInfo.getMarketValue(), symbol + series1, PortfolioUtils.dateFormatter.format(localDate));
            }
        }

        return dataset;
    }

    private DefaultCategoryDataset createMarketValueDataset() {
        String series1 = "Market Value";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        history.getData().forEach((localDate, portfolio) -> {
            portfolio.printBasics(Level.DEBUG);
            dataset.addValue(portfolio.getTotalMarketValue(), series1, portfolio.getProcessingDateString());
            //PortfolioUtils.dateFormatter.format(localDate)
        });

        return dataset;
    }

    private DefaultCategoryDataset createTargetDataset() throws Exception {
        String series1 = " Target";
        String series2 = " Actual";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (Map.Entry<LocalDate, Portfolio> entry : history.getData().entrySet()) {
            LocalDate localDate = entry.getKey();
            Portfolio portfolio = entry.getValue();
            for (StockInfo stockInfo : portfolio.getStocks()) {
                String symbol = stockInfo.getSymbol();
                dataset.addValue(stockInfo.getTargetShare(), symbol + series1, PortfolioUtils.dateFormatter.format(localDate));
                dataset.addValue(stockInfo.getCurrentShare(), symbol + series2, PortfolioUtils.dateFormatter.format(localDate));
            }
        }

        return dataset;
    }

//    public static void main(String[] args) {
//        try {
//            PortfolioHistory history = TestHistoryManager.createSampleHistory();
//
//            SwingUtilities.invokeLater(() -> {
//                try {
//                    PortfolioHistoryChart example = new PortfolioHistoryChart(history);
//                    example.setAlwaysOnTop(true);
//                    example.pack();
//                    example.setSize(1000, 800);
//                    example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
//                    example.setVisible(true);
//                } catch (Exception e) {
//                    e.printStackTrace();
//                }
//            });
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//    }

}