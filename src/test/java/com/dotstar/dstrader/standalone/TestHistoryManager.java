package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.history.SimulatedHistoryManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.Test;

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

    public void testCSV() throws Exception {
        PortfolioHistory ph = TestUtils.createSampleHistory();
        String filename = "testSimpleHistory.csv";
        ph.exportAsCSVToOut(filename);
        TestUtils.compareResourceToOutFile(filename);
    }

    public void tesTimeConversions() {
        Assert.assertNotNull(SimulatedHistoryManager.convertBarTime("20150904"));
        Assert.assertNotNull(SimulatedHistoryManager.convertHistoricalTime("20151001  16:00:00"));
        Assert.assertNotNull(SimulatedHistoryManager.convertHistoricalTime("20151130  16:00:00"));
    }
}
