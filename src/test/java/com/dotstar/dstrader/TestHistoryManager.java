package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.SimulatedOrderExecutor;
import org.testng.annotations.Test;

import java.time.LocalDate;

@Test
public class TestHistoryManager {

    public void testHistoricalRun() throws Exception {
        Portfolio portfolio = Portfolio.createPortfolio("portfolio1.json");
        LocalDate start = LocalDate.parse("2015-10-01");
        new SimpleWrapper().connect();
        portfolio.getHistoryManager().simulateRebalancePeriod(start, 10);
    }


}
