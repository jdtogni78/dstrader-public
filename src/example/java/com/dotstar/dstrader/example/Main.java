package com.dotstar.dstrader.example;
import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.history.MultiPortfolioRunner;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;

import java.time.LocalDate;

public class Main extends SimpleWrapper {

    public static void main(String[] args) {
	// write your code here
        try {
//            dailyRun();
//            testHistory("portfolio1.json", "2015-10-01", "2017-10-01");
//            testHistory("portfolio_growth_simple.json", "2013-01-01", "2021-04-15");
            // TODO create test with following
//             testHistory("portfolio_growth_simple.json", "2013-03-27", "2013-03-30");

            testMultiPortfolio();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void dailyRun() throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager("portfolios/portfolio3.json");

        portfolioManager.accountManager().updateAccountList();
        portfolioManager.accountManager().updateCurrentAccount();
        portfolioManager.priceUpdateManager().updateMissingPrices();

        OrderStatusController.getMain().updateOpenOrders();

        SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
        am.runStrategy();
    }

    public static void testMultiPortfolio() throws Exception {
        try {
            PriceCache.loadCache("multi_cache.json");
        } catch (Exception e) {
            e.printStackTrace();
        }
        MultiPortfolioRunner multiPortfolioRunner = new MultiPortfolioRunner();

        LocalDate startDate = LocalDate.parse("2015-01-01");
        LocalDate endDate   = LocalDate.parse("2021-04-15");
//        LocalDate endDate   = LocalDate.parse("2016-01-01");
//        PriceCache.mainCache().unsetCachedPrices("SPY");

        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_growth_simple.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_growth_simple_no_early_adjustment.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_sp500_95.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_sp500_70.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_spxl_95.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_spxl_50.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_spy3x_50.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_spy_50.json");
        multiPortfolioRunner.addPortfolioFile("portfolios/portfolio_cash.json");
        multiPortfolioRunner.setCashValue(1000.0);
        multiPortfolioRunner.setMonthlyDeposit(500.0);

        try {
            multiPortfolioRunner.simulatePeriod(startDate, endDate);
        } catch (Exception e) {
            e.printStackTrace();
        }
        PriceCache.mainCache().saveCache("multi_cache.json");

        multiPortfolioRunner.createChart("before");
        try {
            multiPortfolioRunner.exportChangesAsCSVToOut("multi");
        } catch (Exception e) {
            e.printStackTrace();
        }
        SimpleWrapper.mainClient().eDisconnect();
    }

    public static void testHistory(String fileName, String start, String end) throws Exception {
        PortfolioManager portfolioManager = new PortfolioManager(fileName);

        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setCashValue(1000.0);

        LocalDate startDate = LocalDate.parse(start);
        LocalDate endDate   = LocalDate.parse(end);

        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.simulatePeriod(startDate, endDate);

        hm.getChanges().createChart("before");

        try {
            PortfolioUtils.exportAsJSONToOut("history_changes1.json", hm.getChanges());
            hm.getChanges().exportAsCSVToOut("history_changes1.csv");
            hm.getHistory().exportAsCSVToOut("history1.csv");
        } catch (Exception e) {
            e.printStackTrace();
        }

//        hm.getHistory().createChart();
//        hm.getHistory().writeToOut("history1.json");
    }
}
