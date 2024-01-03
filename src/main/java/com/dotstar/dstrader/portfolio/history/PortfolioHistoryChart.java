package com.dotstar.dstrader.portfolio.history;

import javax.swing.*;

import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import org.apache.logging.log4j.Level;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.CategoryLabelPositions;
import org.jfree.chart.ui.RectangleInsets;
import org.jfree.data.category.CategoryDataset;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.category.SlidingCategoryDataset;

import java.awt.*;
import java.io.Serial;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class PortfolioHistoryChart extends JFrame {

    @Serial
    private static final long serialVersionUID = 1L;
    private final PortfolioHistory history;

    public PortfolioHistoryChart(PortfolioHistory history, String tag) throws NoPortfolioException {
        super("Portfolio History Chart");
        this.history = history;

        CategoryDataset marketValueDataset = createMarketValueDataset(tag);
        JFreeChart marketValueChart = ChartFactory.createLineChart(
                "Market Value", "Date", "$", marketValueDataset);
        ChartPanel marketValuePanel =
//                new ChartPanel(marketValueChart);
                new ChartPanel(marketValueChart, 5000, 768, 5000, 200, 10000, 1536, true, true, true, true, true, true);
        formatLabels(marketValueChart);

        CategoryDataset targetDataset = createTargetDataset(tag);
        JFreeChart targetChart = ChartFactory.createLineChart(
                "Target", "Date", "Target", targetDataset);
        ChartPanel targetPanel = new ChartPanel(targetChart);
        formatLabels(targetChart);


        CategoryDataset stockMarketValueDataset = createStockDataset(tag);
        JFreeChart chart = ChartFactory.createLineChart(
                "Market Value", "Date", "Market Value", stockMarketValueDataset);
        ChartPanel smvPanel = new ChartPanel(chart);
        formatLabels(chart);

        Container contentPane = getContentPane();
        contentPane.setLayout(new BoxLayout(contentPane, BoxLayout.Y_AXIS));
        contentPane.add(marketValuePanel);
        contentPane.add(targetPanel);
        contentPane.add(smvPanel);
    }

    static void formatLabels(JFreeChart chart) {
        CategoryAxis axis = chart.getCategoryPlot().getDomainAxis();
//        axis.setLabelInsets(new RectangleInsets(20,20,20,20));
        axis.setCategoryLabelPositions(CategoryLabelPositions.UP_45);
//        axis.setTickLabelInsets(new RectangleInsets(1.0, 10.0, 1.0, 10.0));

//        axis.setMaximumCategoryLabelWidthRatio(300.0f);
//        axis.setMaximumCategoryLabelLines(2);
//        axis.setTickLabelFont(axis.getTickLabelFont().deriveFont(5f));
    }

    private CategoryDataset createStockDataset(String tag) {
        String series1 = "Market Value";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
            LocalDateTime localDate = entry.getKey();
            for (Portfolio portfolio : entry.getValue()) {
                if (portfolio.hasTag(tag)) {
                    for (StockInfo stockInfo : portfolio.getStocks()) {
                        String symbol = stockInfo.getSymbol();
                        dataset.addValue(stockInfo.getMarketValue(), symbol, PortfolioUtils.dateDashFormatter.format(localDate));
                    }
                }
            }
        }
        return new SlidingCategoryDataset(dataset,1,10);
//        return dataset;
    }

    private CategoryDataset createMarketValueDataset(String tag) {
        String series1 = "Market Value";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
//            LocalDateTime localDate = entry.getKey();
            List<Portfolio> list = entry.getValue();
            for (Portfolio portfolio : list) {
                if (portfolio.hasTag(tag)) {
                    portfolio.printBasics(Level.DEBUG);
                    dataset.addValue(portfolio.getTotalMarketValue(), series1,
                            portfolio.getRunState().getProcessingDateTime().toLocalDate());
                    //PortfolioUtils.dateFormatter.format(localDate)
                }
            }
        }

        return new SlidingCategoryDataset(dataset,10,10);
//        return dataset;
    }

    private CategoryDataset createTargetDataset(String tag) throws NoPortfolioException {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getData().entrySet()) {
            LocalDateTime localDate = entry.getKey();
            for (Portfolio portfolio : entry.getValue()) {
                if (portfolio.hasTag(tag)) {
                    for (StockInfo stockInfo : portfolio.getStocks()) {
                        String symbol = stockInfo.getSymbol();
//                        dataset.addValue(stockInfo.getTargetShare(), symbol + " target", PortfolioUtils.dateFormatter.format(localDate));
                        dataset.addValue(stockInfo.getTargetShare() + stockInfo.getDeviationTrigger(), symbol + " max", PortfolioUtils.dateDashFormatter.format(localDate));
                        dataset.addValue(stockInfo.getTargetShare() - stockInfo.getDeviationTrigger(), symbol + " min", PortfolioUtils.dateDashFormatter.format(localDate));
                        dataset.addValue(stockInfo.getCurrentShare(), symbol, PortfolioUtils.dateDashFormatter.format(localDate));
                    }
                }
            }
        }

        return new SlidingCategoryDataset(dataset,1,10);
//        return dataset;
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