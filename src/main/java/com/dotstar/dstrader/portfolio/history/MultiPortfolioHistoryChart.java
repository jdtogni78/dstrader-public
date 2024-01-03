package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import org.apache.logging.log4j.Level;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.data.category.CategoryDataset;
import org.jfree.data.category.DefaultCategoryDataset;

import javax.swing.*;
import java.awt.*;
import java.io.Serial;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class MultiPortfolioHistoryChart extends JFrame {

    @Serial
    private static final long serialVersionUID = 1L;
    private final List<PortfolioManager> portfolioManagers;

    public MultiPortfolioHistoryChart(List<PortfolioManager> portfolioManagers, String title, String tag, Dimension size) {
        super("Portfolio History Chart");
        this.portfolioManagers = portfolioManagers;

        CategoryDataset marketValueDataset = createMarketValueDataset(tag);
        JFreeChart marketValueChart = ChartFactory.createLineChart(
                title + " - Market Value", "Date", "$", marketValueDataset);
        ChartPanel marketValuePanel =
            new ChartPanel(marketValueChart, size.width, size.height, size.width, size.height, size.width, size.height,
                    true, true, true, true, true, true);
        PortfolioHistoryChart.formatLabels(marketValueChart);

        CategoryDataset relativeDataset = createMarketValueRelativeDataset(tag);
        JFreeChart relativeChart = ChartFactory.createLineChart(
                title + " - Relative Market Value", "Date", "$", relativeDataset);
        ChartPanel relativePanel =
//                new ChartPanel(relativeChart);
                new ChartPanel(relativeChart, size.width, size.height, size.width, size.height, size.width, size.height,
                        true, true, true, true, true, true);
        PortfolioHistoryChart.formatLabels(relativeChart);

        Container contentPane = getContentPane();
        contentPane.setLayout(new BoxLayout(contentPane, BoxLayout.Y_AXIS));
        contentPane.add(marketValuePanel);
        contentPane.add(relativePanel);
    }

    private CategoryDataset createMarketValueDataset(String tag) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (PortfolioManager portfolioManager : portfolioManagers) {
            HistoryManager history = portfolioManager.getHistoryManager();
            for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getHistory().getData().entrySet()) {
                for (Portfolio portfolio : entry.getValue()) {
                    if (portfolio.hasTag(tag)) {
                        portfolio.printBasics(Level.DEBUG);
                        String name = getPortfolioName(portfolioManager);
                        dataset.addValue(portfolio.getTotalMarketValue(), name,
                                portfolio.getRunState().getProcessingDateTime().toLocalDate());
                    }
                }
            }
        }

        return dataset;
    }

    private CategoryDataset createMarketValueRelativeDataset(String tag) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (PortfolioManager portfolioManager : portfolioManagers) {
            HistoryManager history = portfolioManager.getHistoryManager();
            double first = 0;
            for (Map.Entry<LocalDateTime, List<Portfolio>> entry : history.getHistory().getData().entrySet()) {
                for (Portfolio portfolio : entry.getValue()) {
                    if (portfolio.hasTag(tag)) {
                        portfolio.printBasics(Level.DEBUG);
                        if (first == 0) {
                            first = portfolio.getTotalMarketValue();
                        }
                        String name = getPortfolioName(portfolioManager);
                        dataset.addValue(portfolio.getTotalMarketValue()/first, name,
                                portfolio.getRunState().getProcessingDateTimeString());
                    }
                }
            }
        }

        return dataset;
    }

    private String getPortfolioName(PortfolioManager portfolioManager) {
        String name = portfolioManager.getPortfolio().getName();
        if (portfolioManager.getFileName() != null) {
            name = portfolioManager.getFileName().replaceAll("portfolio", "");
        }
        return name;
    }
}