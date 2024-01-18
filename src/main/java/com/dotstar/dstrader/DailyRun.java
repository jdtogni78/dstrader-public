package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.orders.BaseStrategy;
import com.dotstar.dstrader.portfolio.orders.OrderExecutor;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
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
    static Logger log = LogManager.getLogger("DailyRun");

    public static void main(String[] args) {
        RunReport.log.info("Starting daily run");
        String status = "Failed";
        String runtime = "NA";
        IBWrapper ibWrapper = null;

        if (args.length < 2) {
            log.error("Usage: <portfolio json|API> <runtime> " +
                      "[opt: <tws port> <validate trading hours (true|false)> <dry run: true|false>]");
            return;
        }
        runtime = args[1];

        String base;
        String nameOnly;
        Portfolio portfolio;
        String source = args[0];
        ibWrapper = new IBWrapper();

        if (args.length > 2) {
            ibWrapper.port = Integer.parseInt(args[2]);
        }

        boolean validateHours = true;
        if (args.length > 3) {
            validateHours = Boolean.parseBoolean(args[3]);
        }

        boolean dry = false;
        if (args.length > 4) {
            dry = Boolean.parseBoolean(args[4]);
        }
        OrderExecutor.setDryRun(dry);

        try {
            RunReport.log.info("Processing " + source + " @ " + runtime);
            runPortfolioLoop(ibWrapper, source, validateHours);
            status = "Success";
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.runError(e);
        } finally {
            if (ibWrapper != null)
                ibWrapper.disconnect();
        }

        sendReport(status, runtime, ibWrapper);
        RunReport.log.info("End of daily run");
    }

    private static void runPortfolioLoop(IBWrapper ibWrapper, String source, boolean validateHours) throws Exception {
        String nameOnly;
        Portfolio portfolio;
        String base;
        if (source.equals("API")) {
            TradePortfolio tradePortfolios[] = TradePortfolio.getAllTradePortfolios();
            for (int i = 0; i < tradePortfolios.length; i ++) {
                TradePortfolio tradePortfolio = tradePortfolios[i];
                base = PortfolioUtils.outPath("API_" + tradePortfolio.getAccount_name()).toString();
                nameOnly = "API_" + tradePortfolio.getAccount_name();
                portfolio = Portfolio.createPortfolioFromAPI(tradePortfolio);
                runDailyLoop(ibWrapper, portfolio, base, nameOnly, validateHours);
            }
        } else {
            String fileName = source;
            nameOnly = Path.of(fileName).getFileName().toString();
            base = PortfolioUtils.outPath(nameOnly).toString();
            portfolio = Portfolio.createPortfolioFromFile(fileName);
            runDailyLoop(ibWrapper, portfolio, base, nameOnly, validateHours);
        }
    }

    private static void sendReport(String status, String runtime, IBWrapper ibWrapper) {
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
    }

    private static void runDailyLoop(IBWrapper ibWrapper, Portfolio portfolio, String base,
                                     String nameOnly, boolean validateHours)
            throws Exception {

        String stateFileName = base + ".state";
        String datedName = nameOnly + "." + LocalDate.now().format(PortfolioUtils.dateDashFormatter);
        String beforeCSVFileName = datedName + ".before.csv";
        String beforeJsonFileName = datedName + ".before.json";
        String afterCSVFileName = datedName + ".after.csv";
        String afterJsonFileName = datedName + ".after.json";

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