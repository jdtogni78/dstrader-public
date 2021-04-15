package com.dotstar.dstrader.portfolio.history;

import javax.swing.*;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.data.category.DefaultCategoryDataset;

public class PortfolioHistoryChart extends JFrame {

    private static final long serialVersionUID = 1L;
    private final PortfolioHistory history;

    public PortfolioHistoryChart(PortfolioHistory history) {
        super("Portfolio History Chart");
        this.history = history;
        // Create dataset
        DefaultCategoryDataset dataset = createDataset();
        // Create chart
        JFreeChart chart = ChartFactory.createLineChart(
                "Site Traffic", // Chart title
                "Date", // X-Axis Label
                "Number of Visitor", // Y-Axis Label
                dataset
        );

        ChartPanel panel = new ChartPanel(chart);
        setContentPane(panel);
    }

    private DefaultCategoryDataset createDataset() {

        String series1 = "Market Value";
        String series2 = "Unique Visitor";

        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        history.getData().forEach((localDate, portfolio) -> {
            dataset.addValue(portfolio.getTotalMarketValue(), series1, PortfolioUtils.dateFormatter.format(localDate));
        });

        return dataset;
    }

    public static void main(String[] args) {
        try {
            Portfolio portfolio = Portfolio.createPortfolio("portfolio1.json");
            PortfolioHistory history = new PortfolioHistory();
        } catch (Exception e) {
            e.printStackTrace();
        }
        SwingUtilities.invokeLater(() -> {
            PortfolioHistoryChart example = new PortfolioHistoryChart(null);
            example.setAlwaysOnTop(true);
            example.pack();
            example.setSize(600, 400);
            example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            example.setVisible(true);
        });
    }
}