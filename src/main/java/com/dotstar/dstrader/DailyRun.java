package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.Plan;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.LocalDateTime;

public class DailyRun {
    static Logger log = LogManager.getLogger("DailyRun");

    public static void main(String[] args) {
        RunReport.log.info("Starting daily run");
        try {
            if (args.length == 0) {
                log.error("Usage: <portfolio json> <tws port> <opt: validate trading hours (true|false)>");
                return;
            }
            String fileName = args[0];
            String nameOnly = Path.of(fileName).getFileName().toString();
            String base = PortfolioUtils.outPath(nameOnly).toString();

            String stateFileName = base + ".state";
            String beforeFileName = nameOnly.toString() + ".before";

            if (args.length > 1) {
                int port = Integer.parseInt(args[1]);
                SimpleWrapper.port = port;
            }
            boolean validateHours = true;
            if (args.length > 2) {
                validateHours = Boolean.parseBoolean(args[2]);
            }

            runDailyLoop(fileName, stateFileName, beforeFileName, validateHours);
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.log.error(e.getMessage(), e);
        } finally {
            SimpleWrapper.mainWrapper().disconnect();
        }
        RunReport.log.info("End of daily run");
    }

    private static void runDailyLoop(String fileName, String stateFileName, String beforeFileName, boolean validateHours)
            throws ConfigurationException, IOException, MissingSymbolException, CannotCreateStockInfo, RunnableException,
            NoAccountException, IncompleteAccountException, NoPriceException, URISyntaxException,
            InvalidOrderQuantityException, OrderIdException, HasOpenOrderException, InvalidOrderActionException,
            InsufficientCashException, MarketIsClosedException {

        PortfolioManager portfolioManager = new PortfolioManager(fileName);
        try {
            portfolioManager.restoreState(stateFileName);
        } catch (Exception e) {
            RunReport.log.error(e);
        }

        SimpleWrapper.mainWrapper().patientlyConnect();

        portfolioManager.getPortfolio().getRunState().report();
        portfolioManager.getPortfolio().getRunState().setProcessingDateTime(LocalDateTime.now());
        portfolioManager.getPortfolio().setValidateTradingHours(validateHours);
        // DU0000001

        portfolioManager.accountManager().updateAccountList();
        portfolioManager.accountManager().updateCurrentAccount();
        portfolioManager.priceUpdateManager().updateMissingPrices();

        portfolioManager.getPortfolio().report();
        portfolioManager.getPortfolio().exportAsCSVToOut(beforeFileName);

        portfolioManager.getPortfolio().validateRebalance();

        SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
        Plan plan = am.runStrategy();

        portfolioManager.exportState(stateFileName);
        OrderStatusController.getMain().report(plan);

        if (portfolioManager.errorCount() > 0) {
            RunReport.log.error("Finished with " + portfolioManager.errorCount() + " errors.");
        }
    }

}