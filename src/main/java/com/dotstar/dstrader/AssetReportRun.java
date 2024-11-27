package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.AssetReportHistoryManager;
import com.dotstar.dstrader.portfolio.history.SimulatedHistoryManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.SendMail;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.mail.MessagingException;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class AssetReportRun {
    static Logger log = LogManager.getLogger("AssetReportRun");

    public static void main(String[] args) {
        String runtime = "NA";
        IBWrapper ibWrapper = null;

        String usageStr = "Usage: <mode:history|today> <price|position> <portfolio json|API> <runtime> [if history: <start:date> <end:date>] [opt: <tws port>]";

        int paramMode = 0;
        int paramPosMode = 1;
        int paramPortfolio = 2;
        int paramRuntime = 3;
        int paramStart = 4;
        int paramEnd = 5;
        int paramPort = 6;

        try {
            if (args.length < paramRuntime) {
                log.error(usageStr);
                return;
            }
            String mode = args[paramMode];
            String positionMode = args[paramPosMode];
//            String[] validModes = {"price", "position"};
//            if (Arrays.stream(validModes).noneMatch(s -> s.equals(positionMode))) {
//                log.error("Must be: " + validModes);
//                return;
//            }
            runtime = args[paramRuntime];

            String start = null;
            String end = null;
            ibWrapper = new IBWrapper();

            if (mode.equals("today")) {
                if (args.length > paramStart) {
                    ibWrapper.port = Integer.parseInt(args[paramStart]);
                }
            } else {
                if (args.length <= paramEnd) {
                    log.error(usageStr);
                    return;
                }
                if (args.length > paramPort) {
                    ibWrapper.port = Integer.parseInt(args[paramPort]);
                }
                start = args[paramStart];
                end = args[paramEnd];
            }

            String portName = args[paramPortfolio];
            Portfolio portfolio;
            if (portName.equals("API")) {
                RunReport.info("Processing API @ " + runtime);
                TradePortfolio[] tradePortfolios = TradePortfolio.getAllTradePortfolios();
                for (int i = 0; i < tradePortfolios.length; i ++) {
                    TradePortfolio tradePortfolio = tradePortfolios[i];
                    RunReport.info("Processing portfolio for account " + tradePortfolio.account_name + " and source " +
                            tradePortfolio.source + " @ " + runtime);
                    portfolio = Portfolio.createPortfolioFromAPI(tradePortfolio);
                    runDailyLoopMain(runtime, ibWrapper, mode, positionMode, start, end, portfolio);
                }
            } else {
                String fileName = portName;
                RunReport.info("Processing " + fileName + " @ " + runtime);
                portfolio = Portfolio.createPortfolioFromFile(fileName);
                runDailyLoopMain(runtime, ibWrapper, mode, positionMode, start, end, portfolio);
            }

        } catch (Exception e) {
            e.printStackTrace();
            RunReport.loggedError(e);
        } finally {
            if (ibWrapper != null)
                ibWrapper.disconnect();
        }
        RunReport.info("End of asset report");
    }

    private static void sendEmail(String status, String runtime, String reasons, String accountName)
            throws IOException, MessagingException {
        String body = reasons + PortfolioUtils.loadFromFile("logs/run_report.log");
        String[] files = new String[]{"logs/dstrader.log", "logs/tws.log"};

        SendMail.sendMail(new String[]{"redacted2@users.noreply"},
                "[DSTrader][" + runtime + "][" + accountName + "] Asset Report Run - " + status + " - " +
                        PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now()),
                body, files);
    }

    private static void runDailyLoopMain(String runtime, IBWrapper ibWrapper, String mode, String positionMode, String start, String end, Portfolio portfolio) {
        String status = "Failed";
        try {
            if (mode.equals("today")) {
                RunReport.info("Starting asset report run");
                runDailyLoop(ibWrapper, portfolio, positionMode);
            } else {
                RunReport.info("Starting asset report history run");
                historyRun(ibWrapper, portfolio, start, end, positionMode);
            }
            status = "Success";
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.loggedError(e);
        }

        try {
            if (RunReport.errorCount() > 0) {
                String reasons = portfolio.getReasons();
                String accountName = portfolio.getAccountName();
                if (!status.equals("Success")) {
                    sendEmail(status, runtime, reasons, accountName);
                } else {
                    RunReport.info("No updates to portfolio: wont send email");
                }
                RunReport.clear();
                RunReport.rotateLogs();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

    }

    private static void runDailyLoop(IBWrapper ibWrapper, Portfolio portfolio, String mode)
            throws Exception {

        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolio(portfolio);

        ibWrapper.connect();
        portfolioManager.getPortfolio().getRunState().setProcessingDateTime(LocalDateTime.now());

        portfolioManager.getAccountManager().updateAccountList();
        portfolioManager.getAccountManager().updateCurrentAccount();
        portfolioManager.getPriceUpdateManager().updateMissingPrices();

        portfolioManager.getPortfolio().sendAssetReport(portfolio.getSource(), mode);
        RunReport.finalReport(portfolio.getAccountName());
    }

    public static void historyRun(IBWrapper ibWrapper, Portfolio portfolio, String start, String end, String mode) throws Exception {
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolio(portfolio);

        portfolio.setCashValue(1000.0);

        LocalDateTime startDate = LocalDate.parse(start).atTime(10,0);
        LocalDate endDate = LocalDate.parse(end);

        SimulatedHistoryManager hm = new AssetReportHistoryManager(portfolioManager, portfolio.getSource(), mode);
        hm.simulate(startDate, endDate.atTime(10,0));
    }
}