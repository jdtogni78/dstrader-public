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

    /** Recipients for asset-report and gap-alert emails (kept in sync across senders). */
    private static final String[] REPORT_RECIPIENTS = {"redacted2@users.noreply"};

    /**
     * Past trading days still missing after backfill above this count trigger a gap
     * alert. Overridable via the GAP_ALERT_THRESHOLD env var. Default 0 = alert on any
     * past trading day the pipeline failed to fill (today is always excluded).
     */
    private static final int DEFAULT_GAP_ALERT_THRESHOLD = 0;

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
                    RunReport.info("  Trade Portfolio ID=" + tradePortfolio.id +
                            " start=" + tradePortfolio.start_dt +
                            " end=" + tradePortfolio.end_dt +
                            " created=" + tradePortfolio.created_at +
                            " updated=" + tradePortfolio.updated_at);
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

        // Force JVM exit - IB client library may create non-daemon threads we can't control
        System.exit(0);
    }

    private static void sendEmail(String status, String runtime, String reasons, String accountName)
            throws IOException, MessagingException {
        String body = reasons + PortfolioUtils.loadFromFile("logs/run_report.log");
        String[] files = new String[]{"logs/dstrader.log", "logs/tws.log"};

        SendMail.sendMail(REPORT_RECIPIENTS,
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

        // Build subject with nickname if available
        String accountDisplay = portfolio.getNickName() != null && !portfolio.getNickName().isBlank()
                ? portfolio.getNickName()
                : portfolio.getAccountName();
        String subject = "[DSTrader][" + runtime + "][" + accountDisplay + "] Asset Report - " + status + " - " +
                PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now());

        // Send HTML email with inline charts
        SendMail.sendHtmlMailWithInlineImages(
                REPORT_RECIPIENTS,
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
            // Only send email after price mode to avoid duplicate emails
            // (asset_report.sh runs both position and price modes)
            if (positionMode.equals("price")) {
                RunState runState = portfolio.getRunState();
                sendHtmlEmail(status, runtime, portfolio, runState);
            }
            RunReport.clear();
            RunReport.rotateLogs();
        } catch (Exception e) {
            e.printStackTrace();
            // Fallback to plain text
            if (positionMode.equals("price")) {
                try {
                    sendEmail(status, runtime, portfolio.getReasons(), portfolio.getAccountName());
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        } finally {
            PortfolioLogManager.clearPortfolioContext();
        }
    }

    private static void runDailyLoop(IBWrapper ibWrapper, Portfolio portfolio, String mode)
            throws Exception {

        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolio(portfolio);

        // Restore state file to get allocation history for charts
        String stateFileName = PortfolioUtils.outPath("API_" + portfolio.getAccountName()).toString() + ".state";
        try {
            portfolioManager.restoreState(stateFileName);
            RunReport.info("Restored state from " + stateFileName);
        } catch (Exception e) {
            RunReport.loggedWarn("Could not restore state: " + e.getMessage());
        }

        ibWrapper.connect();
        portfolioManager.getPortfolio().getRunState().setProcessingDateTime(LocalDateTime.now());

        portfolioManager.getAccountManager().updateAccountList();
        portfolioManager.getAccountManager().updateCurrentAccount();
        portfolioManager.getPriceUpdateManager().updateMissingPrices();

        // Capture allocation snapshot for historical charting
        RunState runState = portfolioManager.getPortfolio().getRunState();
        captureAllocationSnapshot(portfolio, runState);

        // Export state to persist allocation history
        try {
            portfolioManager.exportState(stateFileName);
            RunReport.info("Exported state to " + stateFileName);
        } catch (Exception e) {
            RunReport.loggedWarn("Could not export state: " + e.getMessage());
        }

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

            // First pass - backfill all dates
            List<String> failedDates = backfillDates(ibWrapper, gapsResponse.getMissingDates(), tradePortfolios);

            // Retry failed dates after a delay (IB may need time to load historical data)
            if (!failedDates.isEmpty()) {
                int retryDelaySeconds = 30;
                RunReport.info("Waiting " + retryDelaySeconds + " seconds before retrying " + failedDates.size() + " failed dates...");
                try {
                    Thread.sleep(retryDelaySeconds * 1000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                RunReport.info("Retrying " + failedDates.size() + " failed dates...");
                List<String> stillFailed = backfillDates(ibWrapper, failedDates, tradePortfolios);
                if (!stillFailed.isEmpty()) {
                    RunReport.loggedWarn("Still failed after retry: " + stillFailed);
                }
            }

            // Verify the backfill actually closed the gaps. Re-query the API so the
            // alert reflects what truly landed in FamilyFund rather than our local
            // success/failure bookkeeping. "Today" is expected to still be missing
            // here because gaps mode runs before today's prices are posted, so it is
            // excluded from the check.
            verifyGapsClosedAndAlert(runtime, days, exchange, httpUtils);

        } catch (Exception e) {
            RunReport.loggedError("Gap detection mode failed: " + e.getMessage());
            e.printStackTrace();
            sendGapAlert(runtime, "Gap detection FAILED",
                    "The asset-price gap detection/backfill step failed: " + e.getMessage()
                    + "\n\nThe daily price pipeline could not complete gap detection. Check that the "
                    + "FamilyFund API is reachable and that TWS/market data is available.\n");
        }
    }

    /**
     * Re-query the gaps API after backfill and alert (reusing the asset report's
     * email path) when past trading days remain unfilled, i.e. the price pipeline is
     * not catching up. Threshold is configurable via the GAP_ALERT_THRESHOLD env var.
     */
    private static void verifyGapsClosedAndAlert(String runtime, int days, String exchange, HTTPUtils httpUtils) {
        try {
            String queryParams = "days=" + days + "&exchange=" + exchange;
            GapsResponse after = httpUtils.sendGetJson("gaps", queryParams, GapsResponse.class);

            List<String> remaining = unfilledPastGaps(after.getMissingDates(), LocalDate.now());
            int threshold = gapAlertThreshold();

            if (remaining.size() > threshold) {
                RunReport.loggedError("Gap backfill incomplete: " + remaining.size()
                        + " past trading day(s) still missing after backfill: " + remaining);
                sendGapAlert(runtime,
                        "Price gaps NOT filled (" + remaining.size() + " missing)",
                        remaining.size() + " past trading day(s) still have no asset prices after "
                        + "backfill over the last " + days + " days (" + exchange + ").\n\n"
                        + "Missing dates: " + remaining + "\n\n"
                        + "This usually means the price pipeline is not catching up: TWS/market-data "
                        + "fetch is failing, or the daily asset report is not posting prices. "
                        + "Investigate the asset report run and TWS connectivity.\n");
            } else {
                RunReport.info("Gap verification passed: " + remaining.size()
                        + " past trading day(s) missing (threshold " + threshold + ")");
            }
        } catch (Exception e) {
            // If we cannot even confirm the gap state, treat it as a pipeline failure.
            RunReport.loggedError("Gap verification failed: " + e.getMessage());
            sendGapAlert(runtime, "Gap verification FAILED",
                    "Could not re-query the asset-price gaps API after backfill: " + e.getMessage()
                    + "\n\nPipeline health could not be confirmed. Check that FamilyFund is reachable "
                    + "and that the daily asset report is running.\n");
        }
    }

    /**
     * Past trading days (today excluded) that are still reported as missing. Today is
     * excluded because gaps mode runs before today's prices are posted, so it is
     * expected to be absent here and is not a pipeline failure.
     */
    static List<String> unfilledPastGaps(List<String> missingDates, LocalDate today) {
        List<String> result = new ArrayList<>();
        if (missingDates == null) {
            return result;
        }
        String todayStr = today.toString(); // ISO-8601 yyyy-MM-dd, matches the API format
        for (String date : missingDates) {
            if (date != null && !date.equals(todayStr)) {
                result.add(date);
            }
        }
        return result;
    }

    /** Gap-alert threshold from the GAP_ALERT_THRESHOLD env var, or the default. */
    static int gapAlertThreshold() {
        String env = System.getenv("GAP_ALERT_THRESHOLD");
        if (env != null && !env.isBlank()) {
            try {
                return Math.max(0, Integer.parseInt(env.trim()));
            } catch (NumberFormatException e) {
                log.warn("Invalid GAP_ALERT_THRESHOLD '" + env + "', using default "
                        + DEFAULT_GAP_ALERT_THRESHOLD);
            }
        }
        return DEFAULT_GAP_ALERT_THRESHOLD;
    }

    /** Send a gap alert reusing the asset report's SendMail path. Never throws. */
    private static void sendGapAlert(String runtime, String summary, String body) {
        try {
            String subject = "[DSTrader][" + runtime + "] Asset Price Gap Alert - " + summary + " - "
                    + PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now());

            // Attach the run report log if present, but never let a missing log block the alert.
            String tail = "";
            try {
                tail = PortfolioUtils.loadFromFile("logs/run_report.log");
            } catch (IOException ignored) {
                // log not available; send the alert without it
            }
            String fullBody = body + "\n" + tail;
            String[] files = existingFiles("logs/dstrader.log", "logs/tws.log");

            SendMail.sendMail(REPORT_RECIPIENTS, subject, fullBody, files);
        } catch (Exception e) {
            // Never let alerting break the run.
            RunReport.loggedError("Failed to send gap alert email: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /** Returns only the given paths that currently exist, so a missing log never blocks an alert. */
    private static String[] existingFiles(String... paths) {
        List<String> existing = new ArrayList<>();
        for (String path : paths) {
            if (new java.io.File(path).exists()) {
                existing.add(path);
            }
        }
        return existing.toArray(new String[0]);
    }

    /**
     * Backfill prices for the given dates across all portfolios.
     * Returns list of dates that failed (had zero prices for all portfolios).
     */
    private static List<String> backfillDates(IBWrapper ibWrapper, List<String> dates, TradePortfolio[] tradePortfolios) {
        List<String> failedDates = new ArrayList<>();
        int successCount = 0;
        int errorCount = 0;

        for (String missingDate : dates) {
            RunReport.info("Backfilling date: " + missingDate);
            boolean dateHadValidPrices = false;

            try {
                for (TradePortfolio tradePortfolio : tradePortfolios) {
                    try {
                        RunReport.info("  Processing portfolio " + tradePortfolio.account_name + " for " + missingDate);
                        Portfolio portfolio = Portfolio.createPortfolioFromAPI(tradePortfolio);

                        // Fetch historical prices for this single date
                        LocalDate targetDate = LocalDate.parse(missingDate);
                        String endDate = targetDate.plusDays(1).toString();
                        historyRun(ibWrapper, portfolio, missingDate, endDate, "price");

                        // Check if we got valid prices before sending
                        if (!portfolio.hasAllZeroPrices()) {
                            portfolio.sendAssetReport(portfolio.getSource(), "price");
                            dateHadValidPrices = true;
                            RunReport.info("  Successfully backfilled " + tradePortfolio.account_name + " for " + missingDate);
                        } else {
                            RunReport.loggedWarn("  Skipping " + tradePortfolio.account_name + " for " + missingDate + " - no valid prices");
                        }
                    } catch (Exception e) {
                        errorCount++;
                        RunReport.loggedError("  Failed to backfill " + tradePortfolio.account_name + " for " + missingDate + ": " + e.getMessage());
                        log.error("Error backfilling portfolio", e);
                    }
                }

                if (dateHadValidPrices) {
                    successCount++;
                } else {
                    failedDates.add(missingDate);
                }
            } catch (Exception e) {
                errorCount++;
                failedDates.add(missingDate);
                RunReport.loggedError("Failed to process date " + missingDate + ": " + e.getMessage());
                log.error("Error processing date", e);
            }
        }

        RunReport.info("Backfill pass complete: " + successCount + " dates succeeded, " + failedDates.size() + " dates failed, " + errorCount + " errors");
        return failedDates;
    }
}