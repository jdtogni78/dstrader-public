package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.ChartUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import lombok.SneakyThrows;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class MultiPortfolioRunner {
    static Logger log = LogManager.getLogger("MultiPortfolioRunner");
    private List<PortfolioManager> portfolioManagers = new ArrayList<>();
    private IBWrapper ibWrapper;
    private RebalanceHistoryManager historyManager;

    public MultiPortfolioRunner(IBWrapper ibWrapper) {
        this.ibWrapper = ibWrapper;
    }

    public void addPortfolioFile(String fileName) throws ConfigurationException, IOException, MissingSymbolException, CannotCreateStockInfo {
        PortfolioManager portfolioManager = new PortfolioManager(ibWrapper);
        portfolioManager.setPortfolioFile(fileName);
        portfolioManagers.add(portfolioManager);
    }

    public void addPortfolio(Portfolio portfolio) {
        portfolioManagers.add(new PortfolioManager(ibWrapper, portfolio));
    }

    @SneakyThrows
    public void simulatePeriod(LocalDateTime startDate, LocalDate endDate) {
        Exception ex = null;
        for (PortfolioManager portfolioManager : portfolioManagers) {
            log.debug("Simulating " + portfolioManager.getFileName());
//            portfolioManager.makeMain();
            try {
                ibWrapper.setPortfolioManager(portfolioManager);
                historyManager = new RebalanceHistoryManager(portfolioManager);
                historyManager.simulate(startDate, endDate.atTime(10,0));
            } catch (Exception e) {
                ex = e;
                e.printStackTrace();
            }
        }
        if (ex != null) {
            throw ex;
        }
    }

    public void createChart(String title, String tag) {
        SwingUtilities.invokeLater(() -> {
            try {
                DSChart myChart = new DSChart("Portfolio History Chart");
                myChart.marketValueChart(portfolioManagers, title, tag, null);
                myChart.pack();
                myChart.setSize(3000, 1500);
                myChart.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                myChart.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public void saveImage(String filename, String tag, Dimension size) {
        try {
            DSChart myChart = new DSChart("Portfolio History Chart");
            myChart.marketValueChart(portfolioManagers, filename, tag, size);
            ChartUtils.saveImage(filename, tag, myChart);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void exportChangesAsCSVToOut(String multi) throws IOException, URISyntaxException {
        for (PortfolioManager portfolioManager : portfolioManagers) {
            new RebalanceHistoryManager(portfolioManager)
                    .getChanges()
                    .exportAsCSVToOut(multi + portfolioManager.getFileName() + ".csv");
        }
    }

    public void setCashValue(double cashValue) {
        portfolioManagers.forEach(portfolioManager -> portfolioManager.getPortfolio().setCashValue(cashValue));
    }

    public void setMonthlyDeposit(double depositValue) {
        portfolioManagers.forEach(portfolioManager -> portfolioManager.getPortfolio().setMonthlyDeposit(depositValue));
    }
}
