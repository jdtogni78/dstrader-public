package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;

import javax.swing.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class MultiPortfolioRunner {
    private List<PortfolioManager> portfolioManagers = new ArrayList<>();

    public void addPortfolioFile(String fileName) throws Exception {
        portfolioManagers.add(new PortfolioManager(fileName));
    }

    public void simulatePeriod(LocalDate startDate, LocalDate endDate) throws Exception {
        for (PortfolioManager portfolioManager : portfolioManagers) {
            portfolioManager.makeMain();
            portfolioManager.getHistoryManager().simulatePeriod(startDate, endDate);
        }
    }

    public void createChart(String tag) throws Exception {
        SwingUtilities.invokeLater(() -> {
            try {
                MultiPortfolioHistoryChart example = new MultiPortfolioHistoryChart(portfolioManagers, tag);
                example.pack();
                example.setSize(3000, 1500);
                example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                example.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public void exportChangesAsCSVToOut(String multi) throws Exception {
        for (PortfolioManager portfolioManager : portfolioManagers) {
            portfolioManager.getHistoryManager().getChanges().exportAsCSVToOut(multi + portfolioManager.getFileName() + ".csv");
        }
    }

    public void setCashValue(double cashValue) {
        portfolioManagers.forEach(portfolioManager -> portfolioManager.getPortfolio().setCashValue(cashValue));
    }

    public void setMonthlyDeposit(double depositValue) {
        portfolioManagers.forEach(portfolioManager -> portfolioManager.getPortfolio().setMonthlyDeposit(depositValue));
    }
}
