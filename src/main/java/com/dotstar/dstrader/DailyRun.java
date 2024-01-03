package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.orders.BaseStrategy;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.SendMail;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.mail.MessagingException;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public class DailyRun {
    static Logger log = LogManager.getLogger();

    public static void main(String[] args) {
        RunReport.log.info("Starting daily run");
        String status = "Failed";
        String runtime = "NA";
        IBWrapper ibWrapper = null;

        try {
            if (args.length < 2) {
                log.error("Usage: <portfolio json|API> <runtime> [opt: <tws port> <validate trading hours (true|false)>]");
                return;
            }
            runtime = args[1];

            String base;
            String nameOnly;
            Portfolio portfolio;
            if (args[0].equals("API")) {
                RunReport.log.info("Processing API @ " + runtime);
                TradePortfolio tradePortfolioAPI = TradePortfolio.createAPIPortfolio();
                base = PortfolioUtils.outPath("API_" + tradePortfolioAPI.getAccount_name()).toString();
                nameOnly = "API_" + tradePortfolioAPI.getAccount_name();
                portfolio = Portfolio.createPortfolioFromAPI(tradePortfolioAPI);
            } else {
                String fileName = args[0];
                RunReport.log.info("Processing " + fileName + " @ " + runtime);
                nameOnly = Path.of(fileName).getFileName().toString();
                base = PortfolioUtils.outPath(nameOnly).toString();
                portfolio = Portfolio.createPortfolioFromFile(fileName);
            }

            String stateFileName = base + ".state";
            String datedName = nameOnly + "." + LocalDate.now().format(PortfolioUtils.dateDashFormatter);
            String beforeCSVFileName = datedName + ".before.csv";
            String beforeJsonFileName = datedName + ".before.json";
            String afterCSVFileName = datedName + ".after.csv";
            String afterJsonFileName = datedName + ".after.json";

            ibWrapper = new IBWrapper();

            if (args.length > 2) {
                ibWrapper.port = Integer.parseInt(args[2]);
            }

            boolean validateHours = true;
            if (args.length > 3) {
                validateHours = Boolean.parseBoolean(args[3]);
            }

            runDailyLoop(ibWrapper, portfolio, stateFileName,
                    beforeCSVFileName, beforeJsonFileName,
                    afterCSVFileName, afterJsonFileName, validateHours);

            status = "Success";
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.runError(e);
        } finally {
            if (ibWrapper != null)
                ibWrapper.disconnect();
        }

        assert ibWrapper != null;
        Portfolio p = ibWrapper.getPortfolioManager().getPortfolio();
        if (p.neededUpdate() || !status.equals("Success")) {
            try {
                String reasons = p.getReasons();
                String body = reasons + PortfolioUtils.loadFromFile("logs/run_report.log");
                String[] files = new String[]{"logs/dstrader.log", "logs/tws.log"};

                SendMail.sendMail(new String[]{"redacted2@users.noreply"},
                        "[DSTrader][" + runtime + "] Daily Run - " + status + " - " +
                                p.getName() + " - " +
                                PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now()),
                        body, files);
            } catch (MessagingException | IOException e) {
                e.printStackTrace();
            }
        } else {
            RunReport.log.info("No updates to portfolio: wont send email");
        }
        RunReport.log.info("End of daily run");
    }

    private static void runDailyLoop(IBWrapper ibWrapper, Portfolio portfolio, String stateFileName,
                                     String beforeCSVFileName, String beforeJsonFileName,
                                     String afterCSVFileName, String afterJsonFileName, boolean validateHours)
            throws Exception {
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolio(portfolio);
        try {
            portfolioManager.restoreState(stateFileName);
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.runError(e);
        }

        ibWrapper.connect();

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
            RunReport.runWarn("PORTFOLIO IS TOO DISTANT FROM TARGET TOO SOON");
        }

        BaseStrategy am = portfolioManager.getStrategy();
        Plan plan = am.runStrategy();

        try {
            portfolioManager.accountManager().updateCurrentAccountAt(LocalTime.now().plusMinutes(1));
        } catch (RunnableException e) {
            e.printStackTrace();
            RunReport.runError(e);
        }

        portfolioManager.exportState(stateFileName);
        ibWrapper.getOrderStatusController().report(plan);

        portfolioManager.getPortfolio().exportAsCSVToOut(afterCSVFileName);
        portfolioManager.getPortfolio().exportAsJsonToOut(afterJsonFileName);

        if (RunReport.errorCount() > 0) {
            throw new Exception("Finished with " + RunReport.errorCount() + " errors.");
        }
    }

}