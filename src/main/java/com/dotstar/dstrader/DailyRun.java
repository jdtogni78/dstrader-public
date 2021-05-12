package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.Plan;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.SendMail;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.mail.MessagingException;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public class DailyRun {
    static Logger log = LogManager.getLogger("DailyRun");

    public static void main(String[] args) {
        RunReport.log.info("Starting daily run");
        String status = "Failed";

        String[] files = null;
        try {
            if (args.length == 0) {
                log.error("Usage: <portfolio json> <tws port> <opt: validate trading hours (true|false)>");
                return;
            }
            String fileName = args[0];
            String nameOnly = Path.of(fileName).getFileName().toString();
            String base = PortfolioUtils.outPath(nameOnly).toString();

            String stateFileName = base + ".state";
            String datedName = nameOnly + "." + LocalDate.now().format(PortfolioUtils.dateDashFormatter);
            String beforeCSVFileName = datedName + ".before.csv";
            String beforeJsonFileName = datedName + ".before.json";
            String afterCSVFileName = datedName + ".after.csv";
            String afterJsonFileName = datedName + ".after.json";

            if (args.length > 1) {
                int port = Integer.parseInt(args[1]);
                SimpleWrapper.port = port;
            }
            boolean validateHours = true;
            if (args.length > 2) {
                validateHours = Boolean.parseBoolean(args[2]);
            }

            runDailyLoop(fileName, stateFileName,
                    beforeCSVFileName, beforeJsonFileName,
                    afterCSVFileName, afterJsonFileName, validateHours);

            status = "Success";
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.log.error(e.getMessage(), e);
            files = new String[] {"logs/dstrader.log", "logs/tws.log"};
        } finally {
            SimpleWrapper.mainWrapper().disconnect();
        }

        try {
            String body = PortfolioUtils.loadFromFile("logs/run_report.log");
            SendMail.sendMail(new String[]{"redacted2@users.noreply"},
                    "[DSTrader] Daily Run - " + status + " - " +
                            PortfolioManager.mainPortfolioManager().getPortfolio().getName() + " - " +
                            PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now()),
                    body, files);
        } catch (MessagingException | IOException e) {
            e.printStackTrace();
        }
        RunReport.log.info("End of daily run");
    }

    private static void runDailyLoop(String fileName, String stateFileName,
                                     String beforeCSVFileName, String beforeJsonFileName,
                                     String afterCSVFileName, String afterJsonFileName, boolean validateHours)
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
        portfolioManager.getPortfolio().exportAsCSVToOut(beforeCSVFileName);
        portfolioManager.getPortfolio().exportAsJsonToOut(beforeJsonFileName);

        if (!portfolioManager.getPortfolio().validateRebalance()) {
            RunReport.log.error("PORTFOLIO IS TOO DISTANT FROM TARGET TOO SOON");
        }

        SimpleRebalanceStrategy am = portfolioManager.getAdjustmentManager();
        Plan plan = am.runStrategy();

        portfolioManager.accountManager().updateCurrentAccountAt(LocalTime.now().plusMinutes(1));

        portfolioManager.exportState(stateFileName);
        OrderStatusController.getMain().report(plan);

        portfolioManager.getPortfolio().exportAsCSVToOut(afterCSVFileName);
        portfolioManager.getPortfolio().exportAsJsonToOut(afterJsonFileName);

        if (portfolioManager.errorCount() > 0) {
            RunReport.log.error("Finished with " + portfolioManager.errorCount() + " errors.");
        }
    }

}