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
import org.jfree.data.category.DefaultCategoryDataset;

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

        DefaultCategoryDataset marketValueDataset = createMarketValueDataset(tag);
        JFreeChart marketValueChart = ChartFactory.createLineChart(
                "Market Value", "Date", "$", marketValueDataset);
        ChartPanel marketValuePanel = new ChartPanel(marketValueChart);
        formatLabels(marketValueChart);

        DefaultCategoryDataset targetDataset = createTargetDataset(tag);
        JFreeChart targetChart = ChartFactory.createLineChart(
                "Target", "Date", "Target", targetDataset);
        ChartPanel targetPanel = new ChartPanel(targetChart);
        formatLabels(targetChart);


        DefaultCategoryDataset stockMarketValueDataset = createStockDataset(tag);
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
        axis.setCategoryLabelPositions(CategoryLabelPositions.UP_45);
        //axis.setMaximumCategoryLabelWidthRatio(1.0f);
    }

    private DefaultCategoryDataset createStockDataset(String tag) {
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

        return dataset;
    }

    private DefaultCategoryDataset createMarketValueDataset(String tag) {
        String series1 = "Market Value";
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        history.getData().forEach((localDate, list) -> {
            for (Portfolio portfolio : list) {
                if (portfolio.hasTag(tag)) {
                    portfolio.printBasics(Level.DEBUG);
                    dataset.addValue(portfolio.getTotalMarketValue(), series1,
                            portfolio.getRunState().getProcessingDateTimeString());
                    //PortfolioUtils.dateFormatter.format(localDate)
                }
            }
        });

        return dataset;
    }

    private DefaultCategoryDataset createTargetDataset(String tag) throws NoPortfolioException {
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