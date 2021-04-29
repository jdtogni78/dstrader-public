package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.Plan;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import org.apache.log4j.Logger;

import java.time.LocalDate;

public class DailyRun {
    static Logger log = Logger.getLogger("DailyRun");

    public static void main(String[] args) {
        runDaily(args);
    }

    private static void runDaily(String[] args) {
        try {
            if (args.length == 0) {
                log.error("Usage: <portfolio>");
                return;
            }
            String file = args[0];

            PortfolioManager portfolioManager = new PortfolioManager(file);
            portfolioManager.getPortfolio().setProcessingDate(LocalDate.now());
            // TODO Seems like ibgateway sends account data without request

            SimpleWrapper.mainWrapper().patientlyConnect();
            // DU0000001

            portfolioManager.accountManager().updateAccountList();
            portfolioManager.accountManager().updateCurrentAccount();
            portfolioManager.priceUpdateManager().updateMissingPrices();
            // TODO STOP WHEN MARKET IS CLOSED

            portfolioManager.getPortfolio().report();

            OrderStatusController.getMain().updateOpenOrders();

            SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
            Plan plan = am.runStrategy();

            OrderStatusController.getMain().waitForPlanFullfillment(plan);
            OrderStatusController.getMain().report(plan);

//            portfolioManager.getOrderTracker
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.log.error(e.getMessage(), e);
        }
    }

}