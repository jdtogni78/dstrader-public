package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.Plan;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDateTime;

public class DailyRun {
    static Logger log = LogManager.getLogger("DailyRun");

    public static void main(String[] args) {
        runDaily(args);
    }

    private static void runDaily(String[] args) {
        log.info("Starting daily run");
        try {
            if (args.length == 0) {
                log.error("Usage: <portfolio json> <tws port> <opt: validate trading hours (true|false)>");
                return;
            }
            String file = args[0];

            PortfolioManager portfolioManager = new PortfolioManager(file);
            portfolioManager.getPortfolio().setProcessingDateTime(LocalDateTime.now());

            if (args.length > 1) {
                int port = Integer.parseInt(args[1]);
                SimpleWrapper.port = port;
            }
            if (args.length > 2) {
                boolean validateHours = Boolean.parseBoolean(args[2]);
                portfolioManager.getPortfolio().setValidateTradingHours(validateHours);
            }

            SimpleWrapper.mainWrapper().patientlyConnect();
            // DU0000001

            portfolioManager.accountManager().updateAccountList();
            portfolioManager.accountManager().updateCurrentAccount();
            portfolioManager.priceUpdateManager().updateMissingPrices();

            portfolioManager.getPortfolio().report();

            SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
            Plan plan = am.runStrategy();

            OrderStatusController.getMain().report(plan);
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.log.error(e.getMessage(), e);
            SimpleWrapper.mainWrapper().disconnect();
        }
        log.trace("starting daily run");
    }

}