package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.AdjustmentManager;
import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.HistoryManager;

import java.time.LocalDate;

public class Main extends SimpleWrapper {

    public static void main(String[] args) {
	// write your code here
        SimpleWrapper wrapper = new SimpleWrapper();
        wrapper.connect();

        try {
//            dailyRun();
//            testHistory("portfolio1.json", "2015-10-01", "2017-10-01");
            testHistory("portfolio_growth_simple.json", "2013-01-01", "2021-01-11");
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

    public static void testHistory(String fileName, String start, String end) throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager(fileName);
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setCashValue(1000.0);

        LocalDate startDate = LocalDate.parse(start);
        LocalDate endDate   = LocalDate.parse(end);

        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.simulatePeriod(startDate, endDate);
        hm.getChanges().createChart();
        hm.getChanges().writeToOut("history_changes1.json");
//        hm.getHistory().createChart();
//        hm.getHistory().writeToOut("history1.json");
    }
}
