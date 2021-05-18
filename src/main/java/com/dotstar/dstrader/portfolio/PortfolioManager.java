package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.orders.SimulatedOrderExecutor;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.*;

import static java.lang.Thread.sleep;

public class PortfolioManager {
    private static PortfolioManager main;
    private Portfolio portfolio;

    private Set<Integer> errors = new HashSet<>();

    private transient final PriceUpdateManager priceUpdateManager;
    private transient final AccountManager accountManager;
    private transient final SimpleRebalanceStrategy simpleRebalanceStrategy;
    private transient final HistoryManager historyManager;

    static Logger log = LogManager.getLogger("PortfolioManager");
    private String fileName;

    public PortfolioManager(boolean isMain, Portfolio portfolio) {
        if (main == null || isMain) {
            main = this;
        }

        this.portfolio = portfolio;
        priceUpdateManager = new PriceUpdateManager(portfolio);
        accountManager = new AccountManager(portfolio);
        simpleRebalanceStrategy = new SimpleRebalanceStrategy(portfolio);
        historyManager = new HistoryManager(this);
    }

    public PortfolioManager(String fileName) throws ConfigurationException, IOException, MissingSymbolException, CannotCreateStockInfo {
        this(true, Portfolio.createPortfolio(fileName));
        this.fileName = fileName;
    }

    public PortfolioManager() {
        this(true, new Portfolio());
    }

    public void makeMain() {
        main = this;
    }

    public static PortfolioManager mainPortfolioManager() {
        return main;
    }


    public synchronized int errorCount() {
        return errors.size();
    }

    public synchronized void error(int id, int errorCode, String errorMsg) {
        errors.add(id);
        RunReport.log.error("id = " + id + ", errorCode = " + errorCode + ", errorMsg = " + errorMsg);
        // TODO Test error showing
    }

    public PriceUpdateManager priceUpdateManager() {
        return priceUpdateManager;
    }

    public AccountManager accountManager() {
        return accountManager;
    }

    public SimpleRebalanceStrategy getAdjustmentManager() {
        return simpleRebalanceStrategy;
    }

    public HistoryManager getHistoryManager() {
        return historyManager;
    }

    public void startSimulation() {
        portfolio.startSimulation();
        getAdjustmentManager().setExecutor(new SimulatedOrderExecutor(portfolio));
    }

    public Portfolio getPortfolio() {
        return portfolio;
    }

    public String getFileName() {
        return fileName;
    }

    public void exportState(String stateFileName) throws IOException {
        RunReport.log.info("Export state to " + stateFileName);
        PortfolioUtils.exportAsJSONtoFile(stateFileName, getPortfolio().getRunState());
    }

    public void restoreState(String stateFileName) throws IOException {
        RunReport.log.info("Restore state from " + stateFileName);
        RunState runState = PortfolioUtils.loadJsonFromFile(stateFileName, RunState.class);
        if (runState != null) {
            runState.calculateNextUpdate();
            getPortfolio().setRunState(runState);
        }
    }
}
