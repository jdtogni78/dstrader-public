package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.orders.SimulatedOrderExecutor;
import org.apache.log4j.Logger;

import java.util.*;

import static java.lang.Thread.sleep;

public class PortfolioManager {
    private static PortfolioManager mainPortfolioManager;
    private Portfolio portfolio;

    private Set<Integer> errors = new HashSet<>();

    private transient final PriceUpdateManager priceUpdateManager;
    private transient final AccountManager accountManager;
    private transient final SimpleRebalanceStrategy simpleRebalanceStrategy;
    private transient final HistoryManager historyManager;

    static Logger log = Logger.getLogger("PortfolioManager");

    public PortfolioManager(boolean isMain, Portfolio portfolio) {
        if (mainPortfolioManager == null || isMain) {
            mainPortfolioManager = this;
        }

        this.portfolio = portfolio;
        priceUpdateManager = new PriceUpdateManager(portfolio);
        accountManager = new AccountManager(portfolio);
        simpleRebalanceStrategy = new SimpleRebalanceStrategy(portfolio);
        historyManager = new HistoryManager(this);
    }

    public PortfolioManager(String portfolio) throws Exception {
        this(true, Portfolio.createPortfolio(portfolio));
    }

    public PortfolioManager() {
        this(true, new Portfolio());
    }

    public void makeMain() {
        mainPortfolioManager = this;
    }

    public static PortfolioManager mainPortfolioManager() {
        return mainPortfolioManager;
    }


    public boolean hasError(int id) {
        return errors.contains(id);
    }

    public void error(int id, int errorCode, String errorMsg) {
        errors.add(id);
        log.debug("id = " + id + ", errorCode = " + errorCode + ", errorMsg = " + errorMsg);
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
        getAdjustmentManager().setExecutor(new SimulatedOrderExecutor(portfolio));
    }


    public Portfolio getPortfolio() {
        return portfolio;
    }
}
