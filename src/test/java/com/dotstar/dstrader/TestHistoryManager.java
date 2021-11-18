package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Test
public class TestHistoryManager {
    private static final Logger log = LogManager.getLogger("TestHistoryManager");

    public void testSimpleHistory() throws Exception {
        PortfolioHistory ph = TestUtils.createSampleHistory();
        String filename = "testSimpleHistory.json" ;
        PortfolioUtils.exportAsJSONToOut(filename, ph);
        TestUtils.compareResourceToOutJsonFile(filename);

        Portfolio portfolio = ph.getData().values().iterator().next().iterator().next();
        portfolio.exportAsCSVToOut("test_portfolio.csv");
        TestUtils.compareResourceToOutFile("test_portfolio.csv");

        portfolio.report();
    }

    public void testHistoricalRun() throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager = new PortfolioManager(
                ibWrapper, PortfolioUtils.resourcePath("portfolio1.json"));
        ibWrapper.connect();
        ibWrapper.mainClient().reqGlobalCancel();
        portfolioManager.getHistoryManager().setRetries(2);
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setMaxSingleOrder(0.4);
        portfolio.setCashValue(1000.0);
        portfolio.getStockInfoBySymbol("SPXL").setDeviationTrigger(0.04);
        portfolio.getRunState().setRebalancePeriod(3);
        portfolioManager.startSimulation();
        LocalDateTime start = LocalDate.parse("2015-10-01").atTime(12,0);
        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.simulateRebalancePeriod(start, 2);
        PortfolioUtils.exportAsJSONToOut("history_test1.json", hm.getHistory());
        ibWrapper.mainClient().reqGlobalCancel();
    }

    public void testCSV() throws Exception {
        PortfolioHistory ph = TestUtils.createSampleHistory();
        String filename = "testSimpleHistory.csv";
        ph.exportAsCSVToOut(filename);
        TestUtils.compareResourceToOutFile(filename);
    }

    public void tesTimeConversions() {
        Assert.assertNotNull(HistoryManager.convertBarTime("20150904"));
        Assert.assertNotNull(HistoryManager.convertHistoricalTime("20151001  16:00:00"));
        Assert.assertNotNull(HistoryManager.convertHistoricalTime("20151130  16:00:00"));
    }
}
