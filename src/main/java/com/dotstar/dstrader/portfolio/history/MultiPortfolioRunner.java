package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;

import javax.swing.*;
import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class MultiPortfolioRunner {
    private List<PortfolioManager> portfolioManagers = new ArrayList<>();

    public void addPortfolioFile(String fileName) throws ConfigurationException, IOException, MissingSymbolException, CannotCreateStockInfo {
        portfolioManagers.add(new PortfolioManager(fileName));
    }

    public void simulatePeriod(LocalDateTime startDate, LocalDate endDate) throws InvalidOrderQuantityException,
            RunnableException, OrderIdException, MarketIsClosedException, InvalidOrderActionException,
            NoPriceException, HasOpenOrderException, InsufficientCashException, InvalidOrderSizeException {
        for (PortfolioManager portfolioManager : portfolioManagers) {
            portfolioManager.makeMain();
            portfolioManager.getHistoryManager().simulatePeriod(startDate, endDate);
        }
    }

    public void createChart(String tag) {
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

    public void exportChangesAsCSVToOut(String multi) throws IOException, URISyntaxException {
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
