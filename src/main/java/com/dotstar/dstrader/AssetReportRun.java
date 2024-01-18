package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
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
import java.util.Objects;

public class AssetReportRun {
    static Logger log = LogManager.getLogger("AssetReportRun");

    public static void main(String[] args) {
        String status = "Failed";
        String runtime = "NA";
        IBWrapper ibWrapper = null;
        String fundCode = "NA";

        String usageStr = "Usage: <mode:history|today> <price|position> <fund_code> <portfolio json|API> <runtime> [if history: <start:date> <end:date>] [opt: <tws port>]";

        int paramMode = 0;
        int paramPosMode = 1;
        int paramCode = 2;
        int paramPortfolio = 3;
        int paramRuntime = 4;
        int paramStart = 5;
        int paramEnd = 6;
        int paramPort = 7;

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
            fundCode = args[paramCode];
            runtime = args[paramRuntime];

            String start = null;
            String end = null;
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

            ibWrapper = new IBWrapper();
            String portName = args[paramPortfolio];
            Portfolio portfolio;
            if (portName.equals("API")) {
                RunReport.log.info("Processing API @ " + runtime);
                TradePortfolio tradePortfolios[] = TradePortfolio.getAllTradePortfolios();
                for (int i = 0; i < tradePortfolios.length; i ++) {
                    TradePortfolio tradePortfolio = tradePortfolios[i];
                    RunReport.log.info("Fetching portfolio for account " + tradePortfolio.account_name);
                    tradePortfolio = TradePortfolio.getTradePortfolio(tradePortfolio.account_name);
                    portfolio = Portfolio.createPortfolioFromAPI(tradePortfolio);
                    runDailyLoopMain(ibWrapper, fundCode, mode, positionMode, start, end, portfolio);
                }
            } else {
                String fileName = portName;
                RunReport.log.info("Processing " + fileName + " @ " + runtime);
                portfolio = Portfolio.createPortfolioFromFile(fileName);
                runDailyLoopMain(ibWrapper, fundCode, mode, positionMode, start, end, portfolio);
            }

            status = "Success";
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.runError(e);
        } finally {
            if (ibWrapper != null)
                ibWrapper.disconnect();
        }

        try {
            Portfolio p = Objects.requireNonNull(ibWrapper).getPortfolioManager().getPortfolio();
            if (!status.equals("Success")) {
                    String reasons = p.getReasons();
                String body = reasons + PortfolioUtils.loadFromFile("logs/run_report.log");
                String[] files = new String[]{"logs/dstrader.log", "logs/tws.log"};

                SendMail.sendMail(new String[]{"redacted2@users.noreply"},
                        "[DSTrader][" + runtime + "][" + fundCode+ "] Asset Report Run - " + status + " - " +
                                p.getName() + " - " +
                                PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now()),
                        body, files);
            } else {
                RunReport.log.info("No updates to portfolio: wont send email");
            }
        } catch (MessagingException | IOException e) {
            e.printStackTrace();
        }
        RunReport.log.info("End of daily run");
    }

    private static void runDailyLoopMain(IBWrapper ibWrapper, String fundCode, String mode, String positionMode, String start, String end, Portfolio portfolio) throws Exception {
        if (mode.equals("today")) {
            RunReport.log.info("Starting asset report run");
            runDailyLoop(ibWrapper, fundCode, portfolio, positionMode);
        } else {
            RunReport.log.info("Starting asset report history run");
            historyRun(ibWrapper, fundCode, portfolio, start, end, positionMode);
        }
    }

    private static void runDailyLoop(IBWrapper ibWrapper, String fundCode, Portfolio portfolio, String mode)
            throws Exception {

        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolio(portfolio);

        ibWrapper.connect();
        portfolioManager.getPortfolio().getRunState().setProcessingDateTime(LocalDateTime.now());

        portfolioManager.accountManager().updateAccountList();
        portfolioManager.accountManager().updateCurrentAccount();
        portfolioManager.priceUpdateManager().updateMissingPrices();

        portfolioManager.getPortfolio().sendAssetReport(fundCode, mode);

        if (RunReport.errorCount() > 0) {
            throw new Exception("Finished with " + RunReport.errorCount() + " errors.");
        }
    }

    public static void historyRun(IBWrapper ibWrapper, String fundCode, Portfolio portfolio, String start, String end, String mode) throws Exception {
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolio(portfolio);

        portfolio.setCashValue(1000.0);

        LocalDateTime startDate = LocalDate.parse(start).atTime(10,0);
        LocalDate endDate = LocalDate.parse(end);

        HistoryManager hm = portfolioManager.getHistoryManager();
        hm.sendAssetReportPeriod(fundCode, startDate, endDate, mode);
    }
}