package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.AdjustmentManager;
import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.HistoryManager;

import java.time.LocalDate;
import java.util.List;

public class Main extends SimpleWrapper {

    public static void main(String[] args) {
	// write your code here
        SimpleWrapper wrapper = new SimpleWrapper();

        try {
//            dailyRun();
            testHistory();
        } catch (Exception e) {
            e.printStackTrace();
        }


    }

    private static void dailyRun() throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager("portfolio.json");

        portfolioManager.accountManager().updateAccountList();
        portfolioManager.accountManager().updateCurrentAccount();
        portfolioManager.priceUpdateManager().updateMissingPrices();

        AdjustmentManager am = portfolioManager.getAdjustmentManager();
        am.updateOpenOrders();
        am.run();
    }

    public static void testHistory() throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager("portfolio1.json");
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setCashValue(1000.0);
        portfolio.getStockInfoBySymbol("SPXL").setDeviationTrigger(0.04);
//        portfolio.getStockInfoBySymbol("IAU").setDeviationTrigger(0.006);
        portfolioManager.startSimulation();
        LocalDate start = LocalDate.parse("2015-10-01");
        new SimpleWrapper().connect();
        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.simulateRebalancePeriod(start, 10);
        hm.getHistory().createChart();
        hm.getHistory().writeToOut("history_test1.json");
    }
}
