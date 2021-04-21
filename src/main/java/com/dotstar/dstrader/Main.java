package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.HistoryManager;

import java.time.LocalDate;

public class Main extends SimpleWrapper {

    public static void main(String[] args) {
	// write your code here
        try {
//            dailyRun();
//            testHistory("portfolio1.json", "2015-10-01", "2017-10-01");
            testHistory("portfolio_growth_simple.json", "2013-01-01", "2021-04-15");
            // TODO create test with following
//             testHistory("portfolio_growth_simple.json", "2013-03-27", "2013-03-30");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void dailyRun() throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager("portfolio.json");
        SimpleWrapper wrapper = new SimpleWrapper();
        wrapper.connect();


        portfolioManager.accountManager().updateAccountList();
        portfolioManager.accountManager().updateCurrentAccount();
        portfolioManager.priceUpdateManager().updateMissingPrices();

        SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
        am.updateOpenOrders();
        am.runStrategy();
    }

    public static void testHistory(String fileName, String start, String end) throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager(fileName);
        SimpleWrapper wrapper = new SimpleWrapper();
        wrapper.connect();

        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setCashValue(1000.0);

        LocalDate startDate = LocalDate.parse(start);
        LocalDate endDate   = LocalDate.parse(end);

        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.simulatePeriod(startDate, endDate);

        hm.getChanges().createChart("before");

        try {
            hm.getChanges().exportAsJSONToOut("history_changes1.json");
            hm.getChanges().exportAsCSVToOut("history_changes1.csv");
            hm.getHistory().exportAsCSVToOut("history1.csv");
        } catch (Exception e) {
            e.printStackTrace();
        }

//        hm.getHistory().createChart();
//        hm.getHistory().writeToOut("history1.json");
    }
}
