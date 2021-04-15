package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.Portfolio;
import org.apache.log4j.LogManager;
import org.apache.log4j.Logger;
import org.testng.annotations.Test;

import java.time.LocalDate;

@Test
public class TestHistoryManager {
    private static final Logger log = LogManager.getLogger(TestHistoryManager.class.getName());

    public void testHistoricalRun() throws Exception {
        Portfolio portfolio = Portfolio.createPortfolio("portfolio1.json");
        portfolio.setCashValue(1000.0);
        portfolio.getStockInfoBySymbol("SPXL").setDeviationTrigger(0.04);
//        portfolio.getStockInfoBySymbol("IAU").setDeviationTrigger(0.006);
        portfolio.startSimulation();
        LocalDate start = LocalDate.parse("2015-10-01");
        new SimpleWrapper().connect();
        portfolio.getHistoryManager().simulateRebalancePeriod(start, 2);
        portfolio.getHistoryManager().getHistory().createChart();
    }


}
