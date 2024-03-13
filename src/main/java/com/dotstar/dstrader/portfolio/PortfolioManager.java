package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.history.SimulatedHistoryManager;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.history.RebalanceHistoryManager;
import com.dotstar.dstrader.portfolio.history.Simulator;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.orders.BaseStrategy;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import lombok.Getter;
import lombok.Setter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;

public class PortfolioManager {
    static Logger log = LogManager.getLogger("PortfolioManager");

//    private static PortfolioManager main;
    @Getter
    private final IBWrapper ibWrapper;
    @Getter
    private Portfolio portfolio;

    private transient final PriceUpdateManager priceUpdateManager;
    private transient final AccountManager accountManager;
    private transient final BaseStrategy investStrategy;
    @Getter
    private transient SimulatedHistoryManager historyManager;
    @Getter
    private transient Simulator simulator;

    public PortfolioManager(IBWrapper ibWrapper, Portfolio portfolio) {
        this.ibWrapper = ibWrapper;
        historyManager = new RebalanceHistoryManager(this); // TODO: update on add portfolio
        if (ibWrapper != null) {
            this.ibWrapper.setPortfolioManager(this);
        }
        investStrategy = BaseStrategy.getStrategy(ibWrapper, portfolio);
        this.portfolio = portfolio;
        priceUpdateManager = new PriceUpdateManager(ibWrapper, portfolio);
        accountManager = new AccountManager(ibWrapper, portfolio);
    }

    public PortfolioManager(IBWrapper ibWrapper) {
        this(ibWrapper, new Portfolio());
    }

    public void setHistoryManager(SimulatedHistoryManager historyManager) {
        this.historyManager = historyManager;
        this.ibWrapper.setPortfolioManager(this);
    }

    public void setPortfolioFile(String fileName) throws ConfigurationException, IOException, MissingSymbolException, CannotCreateStockInfo {
        portfolio = Portfolio.createPortfolioFromFile(fileName);
        setPortfolio(portfolio);
    }

    public void setPortfolio(Portfolio portfolio) {
        this.portfolio = portfolio;
        priceUpdateManager.setPortfolio(portfolio);
        accountManager.setPortfolio(portfolio);
        investStrategy.setPortfolio(portfolio);
    }

    public PriceUpdateManager priceUpdateManager() {
        return priceUpdateManager;
    }

    public AccountManager accountManager() {
        return accountManager;
    }

    public BaseStrategy getStrategy() {
        return investStrategy;
    }

    public void startSimulation(PriceCache priceCache, OrderStatusController orderStatusController) {
        portfolio.startSimulation();
        orderStatusController.reset();
        simulator = new Simulator(portfolio, priceCache, orderStatusController);
        getStrategy().setExecutor(simulator.getOrderExecutor());
    }

    public String getFileName() {
        return portfolio.getName();
    }

    public void exportState(String stateFileName) throws IOException {
        RunReport.info("Export state to " + stateFileName);
        PortfolioUtils.exportAsJSONtoFile(stateFileName, getPortfolio().getRunState());
    }

    public void restoreState(String stateFileName) throws IOException {
        RunReport.info("Restore state from " + stateFileName);
        RunState runState = PortfolioUtils.loadJsonFromFile(stateFileName, RunState.class);
        if (runState != null) {
            runState.calculateNextUpdate();
            getPortfolio().setRunState(runState);
        }
    }

//    public IBWrapper getIBWrapper() {
//        return ibWrapper;
//    }

}
