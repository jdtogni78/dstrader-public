package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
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
                historyManager.simulate(startDate, endDate);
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
                MultiPortfolioHistoryChart example = new MultiPortfolioHistoryChart(portfolioManagers, title, tag, null);
                example.pack();
                example.setSize(3000, 1500);
                example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                example.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public void saveImage(String filename, String tag, Dimension size) {
        try {
            MultiPortfolioHistoryChart example = new MultiPortfolioHistoryChart(portfolioManagers, filename, tag, size);
//            example.setMinimumSize(new Dimension(6000, 1500));
//            example.pack();

            Component c = example.getContentPane();
            JFrame frame = new JFrame();
            frame.setBackground(Color.WHITE);
            frame.setUndecorated(true);
            frame.getContentPane().add(c);
            frame.pack();
            BufferedImage bi = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = bi.createGraphics();
            c.print(graphics);
            graphics.dispose();
            frame.dispose();
            example.dispose();

            File outputfile = new File(PortfolioUtils.outPath(filename) + "_" + tag + ".png");
            ImageIO.write(bi, "png", outputfile);
            log.info("Saved image to " + outputfile.getAbsolutePath());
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

    public void exportImage() {

    }

}
