package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import org.apache.log4j.Level;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.CategoryLabelPositions;
import org.jfree.data.category.DefaultCategoryDataset;

import javax.swing.*;
import java.awt.*;
import java.io.Serial;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public class MultiPortfolioHistoryChart extends JFrame {

    @Serial
    private static final long serialVersionUID = 1L;
    private final List<PortfolioManager> portfolioManagers;

    public MultiPortfolioHistoryChart(List<PortfolioManager> portfolioManagers, String tag) throws Exception {
        super("Portfolio History Chart");
        this.portfolioManagers = portfolioManagers;

        DefaultCategoryDataset marketValueDataset = createMarketValueDataset(tag);
        JFreeChart marketValueChart = ChartFactory.createLineChart(
                "Market Value", "Date", "$", marketValueDataset);
        ChartPanel marketValuePanel = new ChartPanel(marketValueChart);
        PortfolioHistoryChart.formatLabels(marketValueChart);

        DefaultCategoryDataset relativeDataset = createMarketValueRelativeDataset(tag);
        JFreeChart relativeChart = ChartFactory.createLineChart(
                "Relative Market Value", "Date", "$", relativeDataset);
        ChartPanel relativePanel = new ChartPanel(relativeChart);
        PortfolioHistoryChart.formatLabels(relativeChart);

        Container contentPane = getContentPane();
        contentPane.setLayout(new BoxLayout(contentPane, BoxLayout.Y_AXIS));
        contentPane.add(marketValuePanel);
        contentPane.add(relativePanel);
    }

    private DefaultCategoryDataset createMarketValueDataset(String tag) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (PortfolioManager portfolioManager : portfolioManagers) {
            HistoryManager history = portfolioManager.getHistoryManager();
            for (Map.Entry<LocalDate, List<Portfolio>> entry : history.getHistory().getData().entrySet()) {
                for (Portfolio portfolio : entry.getValue()) {
                    if (portfolio.hasTag(tag)) {
                        portfolio.printBasics(Level.DEBUG);
                        dataset.addValue(portfolio.getTotalMarketValue(), portfolioManager.getFileName(), portfolio.getProcessingDateString());
                    }
                }
            }
        }

        return dataset;
    }

    private DefaultCategoryDataset createMarketValueRelativeDataset(String tag) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();

        for (PortfolioManager portfolioManager : portfolioManagers) {
            HistoryManager history = portfolioManager.getHistoryManager();
            double first = 0;
            for (Map.Entry<LocalDate, List<Portfolio>> entry : history.getHistory().getData().entrySet()) {
                for (Portfolio portfolio : entry.getValue()) {
                    if (portfolio.hasTag(tag)) {
                        portfolio.printBasics(Level.DEBUG);
                        if (first == 0) {
                            first = portfolio.getTotalMarketValue();
                        }
                        dataset.addValue(portfolio.getTotalMarketValue()/first, portfolioManager.getFileName(), portfolio.getProcessingDateString());
                    }
                }
            }
        }

        return dataset;
    }}