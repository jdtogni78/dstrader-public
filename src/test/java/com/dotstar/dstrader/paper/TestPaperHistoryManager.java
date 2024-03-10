package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.RebalanceHistoryManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Test
public class TestPaperHistoryManager {
    private static final Logger log = LogManager.getLogger("TestPaperHistoryManager");

    public void testHistoricalRun() throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolioFile(PortfolioUtils.resourcePath("portfolio1.json"));
        ibWrapper.connect();
        ibWrapper.mainClient().reqGlobalCancel();
        RebalanceHistoryManager historyManager = new RebalanceHistoryManager(portfolioManager);
        historyManager.setRetries(2);
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setMaxSingleOrder(0.4);
        portfolio.setCashValue(1000.0);
        portfolio.getStockInfoBySymbol("SPXL").setDeviationTrigger(0.04);
        portfolio.getRunState().setRebalancePeriod(3);
        portfolioManager.startSimulation(null, ibWrapper.getOrderStatusController());

        LocalDateTime start = LocalDate.parse("2015-10-01").atTime(12,0);
        int days = portfolio.getRunState().getRebalancePeriod() * 2;
        historyManager.simulate(start, days);

        PortfolioUtils.exportAsJSONToOut("history_test1.json", historyManager.getHistory());
        ibWrapper.mainClient().reqGlobalCancel();
        ibWrapper.disconnect();
    }
}
