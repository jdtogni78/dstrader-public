package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.SendMail;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.mail.MessagingException;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class AssetReportRun {
    static Logger log = LogManager.getLogger("DailyRun");

    public static void main(String[] args) {
        String status = "Failed";
        String runtime = "NA";
        IBWrapper ibWrapper = null;
        String fundCode = "NA";
        try {
            if (args.length < 4) {
                log.error("Usage: <mode:history|today> <fund_code> <portfolio json> <runtime> [if history: <start:date> <end:date>] [opt: <tws port>]");
                return;
            }
            String mode = args[0];
            fundCode = args[1];
            String fileName = args[2];
            runtime = args[3];
            RunReport.log.info("Processing " + fileName + " @ " + runtime);

            ibWrapper = new IBWrapper();
            if (mode.equals("today")) {
                if (args.length > 4) {
                    ibWrapper.port = Integer.parseInt(args[4]);
                }
                RunReport.log.info("Starting asset report run");

                runDailyLoop(ibWrapper, fundCode, fileName);
            } else {
                if (args.length < 6) {
                    log.error("Usage: <mode:history|today> <portfolio json> <runtime> [if history: <start:date> <end:date>] [opt: <tws port>]");
                    return;
                }
                String start = args[4];
                String end = args[5];
                if (args.length > 6) {
                    ibWrapper.port = Integer.parseInt(args[6]);
                }
                RunReport.log.info("Starting asset report history run");

                historyRun(ibWrapper, fundCode, fileName, start, end);
            }

            status = "Success";
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.runError(e);
        } finally {
            if (ibWrapper != null)
                ibWrapper.disconnect();
        }

        Portfolio p = ibWrapper.getPortfolioManager().getPortfolio();
        if (!status.equals("Success")) {
            try {
                String reasons = p.getReasons();
                String body = reasons + PortfolioUtils.loadFromFile("logs/run_report.log");
                String[] files = new String[]{"logs/dstrader.log", "logs/tws.log"};

                SendMail.sendMail(new String[]{"redacted2@users.noreply"},
                        "[DSTrader][" + runtime + "][" + fundCode+ "] Asset Report Run - " + status + " - " +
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

    private static void runDailyLoop(IBWrapper ibWrapper, String fundCode, String fileName)
            throws Exception {

        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.addPortfolio(fileName);

        ibWrapper.connect();
        portfolioManager.getPortfolio().getRunState().setProcessingDateTime(LocalDateTime.now());

        portfolioManager.accountManager().updateAccountList();
        portfolioManager.accountManager().updateCurrentAccount();
        portfolioManager.priceUpdateManager().updateMissingPrices();

        portfolioManager.getPortfolio().sendAssetReport(fundCode, true);

        if (RunReport.errorCount() > 0) {
            throw new Exception("Finished with " + RunReport.errorCount() + " errors.");
        }
    }

    public static void historyRun(IBWrapper ibWrapper, String fundCode, String fileName, String start, String end) throws Exception {
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.addPortfolio(fileName);

        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolio.setCashValue(1000.0);

        LocalDateTime startDate = LocalDate.parse(start).atTime(10,0);
        LocalDate endDate = LocalDate.parse(end);

        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.sendAssetPricesPeriod(fundCode, startDate, endDate);
    }
}