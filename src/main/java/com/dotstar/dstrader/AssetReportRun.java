package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.AssetReportHistoryManager;
import com.dotstar.dstrader.portfolio.history.SimulatedHistoryManager;
import com.dotstar.dstrader.portfolio.model.GapsResponse;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.report.*;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.utils.HTTPUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.SendMail;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.mail.MessagingException;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

public class AssetReportRun {
    static Logger log = LogManager.getLogger("AssetReportRun");

    public static void main(String[] args) {
        String runtime = "NA";
        IBWrapper ibWrapper = null;

        String usageStr = "Usage:\n" +
                "  gaps <runtime> [days] [exchange] [tws port]\n" +
                "  history <price|position> <portfolio json|API> <runtime> <start:date> <end:date> [tws port]\n" +
                "  today <price|position> <portfolio json|API> <runtime> [tws port]";

        int paramMode = 0;
        int paramPosMode = 1;
        int paramPortfolio = 2;
        int paramRuntime = 3;
        int paramStart = 4;
        int paramEnd = 5;
        int paramPort = 6;

        try {
            if (args.length < 1) {
                log.error(usageStr);
                return;
            }
            String mode = args[paramMode];

            // Handle gaps mode separately
            if (mode.equals("gaps")) {
                if (args.length < 2) {
                    log.error(usageStr);
                    return;
                }
                runtime = args[1];
                int days = args.length > 2 ? Integer.parseInt(args[2]) : 30;
                String exchange = args.length > 3 ? args[3] : "NYSE";
                int twsPort = args.length > 4 ? Integer.parseInt(args[4]) : 7497;

                ibWrapper = new IBWrapper();
                ibWrapper.port = twsPort;
                ibWrapper.connect();
                runGapsMode(runtime, ibWrapper, days, exchange);
                if (ibWrapper != null)
                    ibWrapper.disconnect();
                RunReport.info("End of gaps mode");
                return;
            }

            if (args.length < paramRuntime) {
                log.error(usageStr);
                return;
            }
            String positionMode = args[paramPosMode];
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

    private static void sendHtmlEmail(String status, String runtime, Portfolio portfolio, RunState runState)
            throws IOException, MessagingException {
        // Collect report data
        ReportDataCollector reportData = new ReportDataCollector();
        reportData.collectFromPortfolio(portfolio);

        // Add errors and warnings from RunReport
        RunReport.getErrors().forEach(reportData::addError);
        RunReport.getWarns().forEach(reportData::addWarning);

        // Generate per-stock charts
        Map<String, String> chartPaths = generateCharts(portfolio, runState);

        // Build HTML email
        HtmlEmailBuilder htmlBuilder = new HtmlEmailBuilder();
        String htmlBody = htmlBuilder.buildAssetReportWithCharts(reportData, chartPaths.keySet());

        // Prepare attachments (log files)
        List<String> attachments = new ArrayList<>();
        String portfolioLogPath = PortfolioLogManager.getLogFilePath(portfolio.getAccountName());
        if (new java.io.File(portfolioLogPath).exists()) {
            attachments.add(portfolioLogPath);
        }
        attachments.add("logs/run_report.log");

        // Build subject
        String subject = "[DSTrader][" + runtime + "][" + portfolio.getAccountName() + "] Asset Report - " + status + " - " +
                PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now());

        // Send HTML email with inline charts
        SendMail.sendHtmlMailWithInlineImages(
                new String[]{"redacted2@users.noreply"},
                subject,
                htmlBody,
                attachments.toArray(new String[0]),
                chartPaths
        );
    }

    private static Map<String, String> generateCharts(Portfolio portfolio, RunState runState) {
        Map<String, String> chartPaths = new LinkedHashMap<>();
        try {
            AllocationBandChartGenerator chartGen = new AllocationBandChartGenerator();
            List<AllocationSnapshot> history = runState != null ? runState.getAllocationHistory() : null;

            for (var stock : portfolio.getStocks()) {
                String symbol = stock.getSymbol();
                String chartPath = "logs/asset-chart-" + portfolio.getAccountName() + "-" + symbol + ".png";

                try {
                    var chart = chartGen.createStockChartFromHistory(symbol, history);
                    chartGen.saveAsPng(chart, chartPath, 600, 300);
                    chartPaths.put(symbol, chartPath);
                } catch (Exception e) {
                    log.warn("Failed to generate chart for " + symbol + ": " + e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("Failed to generate charts: " + e.getMessage());
        }
        return chartPaths;
    }

    private static void captureAllocationSnapshot(Portfolio portfolio, RunState runState) {
        try {
            String dateStr = LocalDate.now().format(PortfolioUtils.dateDashFormatter);
            Map<String, AllocationSnapshot.StockSnapshot> stockMap = new HashMap<>();

            double totalMV = portfolio.getTotalMarketValue();
            for (var stock : portfolio.getStocks()) {
                double currentShare = totalMV > 0 ? stock.getMarketValue() / totalMV : 0;
                stockMap.put(stock.getSymbol(), AllocationSnapshot.StockSnapshot.builder()
                        .symbol(stock.getSymbol())
                        .currentShare(currentShare)
                        .targetShare(stock.getTargetShare())
                        .minShare(stock.getTargetShare() - stock.getDeviationTrigger())
                        .maxShare(stock.getTargetShare() + stock.getDeviationTrigger())
                        .marketValue(stock.getMarketValue())
                        .build());
            }

            AllocationSnapshot snapshot = AllocationSnapshot.builder()
                    .date(dateStr)
                    .stocks(stockMap)
                    .build();

            runState.addAllocationSnapshot(snapshot);
            RunReport.info("Captured allocation snapshot with " + stockMap.size() + " stocks");
        } catch (Exception e) {
            log.warn("Failed to capture allocation snapshot: " + e.getMessage());
        }
    }

    private static void runDailyLoopMain(String runtime, IBWrapper ibWrapper, String mode, String positionMode, String start, String end, Portfolio portfolio) {
        String status = "Failed";
        PortfolioLogManager.setPortfolioContext(portfolio.getAccountName());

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
            // Always send HTML email for asset reports (shows current state)
            RunState runState = portfolio.getRunState();
            sendHtmlEmail(status, runtime, portfolio, runState);
            RunReport.clear();
            RunReport.rotateLogs();
        } catch (Exception e) {
            e.printStackTrace();
            // Fallback to plain text
            try {
                sendEmail(status, runtime, portfolio.getReasons(), portfolio.getAccountName());
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        } finally {
            PortfolioLogManager.clearPortfolioContext();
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

    private static void runGapsMode(String runtime, IBWrapper ibWrapper, int days, String exchange) {
        try {
            RunReport.info("Starting gap detection mode: days=" + days + ", exchange=" + exchange);

            // Call FamilyFund gaps API
            HTTPUtils httpUtils = new HTTPUtils();
            String queryParams = "days=" + days + "&exchange=" + exchange;
            GapsResponse gapsResponse = httpUtils.sendGetJson("gaps", queryParams, GapsResponse.class);

            RunReport.info("Gaps API response: " + gapsResponse.toString());

            if (gapsResponse.getMissingCount() == 0) {
                RunReport.info("No gaps detected in the last " + days + " days for " + exchange);
                return;
            }

            RunReport.info("Found " + gapsResponse.getMissingCount() + " missing dates. Starting backfill...");

            // Get all portfolios from API
            TradePortfolio[] tradePortfolios = TradePortfolio.getAllTradePortfolios();

            int successCount = 0;
            int errorCount = 0;

            // For each missing date, backfill all portfolios
            for (String missingDate : gapsResponse.getMissingDates()) {
                RunReport.info("Backfilling date: " + missingDate);

                try {
                    for (TradePortfolio tradePortfolio : tradePortfolios) {
                        try {
                            RunReport.info("  Processing portfolio " + tradePortfolio.account_name + " for " + missingDate);
                            Portfolio portfolio = Portfolio.createPortfolioFromAPI(tradePortfolio);

                            // Fetch historical prices for this single date
                            // Note: end date must be +1 day to fetch data for the target date
                            // (DAYS.between same date = 0, need at least 1 day)
                            LocalDate targetDate = LocalDate.parse(missingDate);
                            String endDate = targetDate.plusDays(1).toString();
                            historyRun(ibWrapper, portfolio, missingDate, endDate, "price");

                            // Send the fetched prices to FamilyFund
                            portfolio.sendAssetReport(portfolio.getSource(), "price");

                            RunReport.info("  Successfully backfilled " + tradePortfolio.account_name + " for " + missingDate);
                        } catch (Exception e) {
                            errorCount++;
                            RunReport.loggedError("  Failed to backfill " + tradePortfolio.account_name + " for " + missingDate + ": " + e.getMessage());
                            log.error("Error backfilling portfolio", e);
                        }
                    }
                    successCount++;
                } catch (Exception e) {
                    errorCount++;
                    RunReport.loggedError("Failed to process date " + missingDate + ": " + e.getMessage());
                    log.error("Error processing date", e);
                }
            }

            RunReport.info("Gap backfill complete: " + successCount + " dates processed, " + errorCount + " errors");

        } catch (Exception e) {
            RunReport.loggedError("Gap detection mode failed: " + e.getMessage());
            e.printStackTrace();
        }
    }
}