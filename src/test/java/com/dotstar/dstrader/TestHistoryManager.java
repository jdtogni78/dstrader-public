package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.annotations.Test;

import java.time.LocalDate;

@Test
public class TestHistoryManager {
    private static final Logger log = LogManager.getLogger("TestHistoryManager");

    public void testSimpleHistory() throws Exception {
        PortfolioHistory ph = TestUtils.createSampleHistory();
        String filename = "testSimpleHistory.json";
        PortfolioUtils.exportAsJSONToOut(filename, ph);
        TestUtils.compareResourceToOutFile(filename);
    }

    public void testHistoricalRun() throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager("portfolio1.json");
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setCashValue(1000.0);
        portfolio.getStockInfoBySymbol("SPXL").setDeviationTrigger(0.04);
//        portfolio.getStockInfoBySymbol("IAU").setDeviationTrigger(0.006);
        portfolioManager.startSimulation();
        LocalDate start = LocalDate.parse("2015-10-01");
        new SimpleWrapper().connect();
        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.simulateRebalancePeriod(start, 2);
//        hm.getHistory().createChart();
        PortfolioUtils.exportAsJSONToOut("history_test1.json", hm.getHistory());
    }

    public void testCSV() throws Exception {
        PortfolioHistory ph = TestUtils.createSampleHistory();
        String filename = "testSimpleHistory.csv";
        ph.exportAsCSVToOut(filename);
        TestUtils.compareResourceToOutFile(filename);
    }
}
