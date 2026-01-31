package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.orders.BaseStrategy;
import com.dotstar.dstrader.portfolio.orders.OrderExecutor;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.report.AllocationBandChartGenerator;
import com.dotstar.dstrader.portfolio.report.AllocationSnapshot;
import com.dotstar.dstrader.portfolio.report.HtmlEmailBuilder;
import com.dotstar.dstrader.portfolio.report.PortfolioLogManager;
import com.dotstar.dstrader.portfolio.report.ReportDataCollector;
import com.dotstar.dstrader.portfolio.report.StockAllocationData;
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
import java.util.ArrayList;
import java.util.List;

public class DailyRun {
    Logger log = LogManager.getLogger("DailyRun");
    private boolean dontRunStrategy;
    private boolean dontExecuteOrders;
    private boolean dontValidateTradingHours;
    private boolean dontUpdateAccountAfterRun;
    private List<String> allErros;
    private List<String> allWarns;
    private Plan currentPlan;
    private String currentRuntime;

    public static void main(String[] args) {
        new DailyRun().mainRun(args);
    }

    public void mainRun(String[] args) {
        BuildInfo.logBuildInfo();
        RunReport.info("Starting daily run");

        if (args.length < 2) {
            log.error("Usage: <portfolio json|API> <runtime> [opt: <tws port>]");
            return;
        }
        String runtime = args[1];
        String source = args[0];
        IBWrapper ibWrapper = new IBWrapper();

        if (args.length > 2) {
            ibWrapper.port = Integer.parseInt(args[2]);
        }

        RunReport.info("Reading environment variables");
        dontExecuteOrders         = getEnvBoolean("DSTRADER_DONT_EXECUTE_ORDERS");
        dontRunStrategy           = getEnvBoolean("DSTRADER_DONT_RUN_STRATEGY");
        dontValidateTradingHours  = getEnvBoolean("DSTRADER_DONT_VALIDATE_TRADING_HOURS");
        dontUpdateAccountAfterRun = getEnvBoolean("DSTRADER_DONT_UPDATE_ACCOUNT_AFTER_RUN");

        OrderExecutor.setDryRun(dontExecuteOrders);

        try {
            RunReport.info("Processing " + source + " @ " + runtime);
            runPortfolioLoop(runtime, ibWrapper, source);
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.loggedError(e);
        } finally {
            if (ibWrapper != null) ibWrapper.disconnect();
            allErros.forEach(RunReport::loggedError);
            allWarns.forEach(RunReport::loggedWarn);
        }

        if (RunReport.errorCount() > 0) {
            sendReport(runtime, "Reading error", "Error");
        }
        RunReport.info("End of daily run");
    }

    private boolean getEnvBoolean(String varName) {
        boolean b = Boolean.parseBoolean(System.getenv(varName));
        if (b) RunReport.info(varName + " is set");
        return b;
    }

    private void runPortfolioLoop(String runtime, IBWrapper ibWrapper, String source)
            throws Exception {
        String nameOnly;
        Portfolio portfolio;
        String base;
        if (source.equals("API")) {
            TradePortfolio tradePortfolios[] = TradePortfolio.getAllTradePortfolios();
            for (int i = 0; i < tradePortfolios.length; i ++) {
                TradePortfolio tradePortfolio = tradePortfolios[i];
                RunReport.info("Processing trade portfolio ID=" + tradePortfolio.id +
                        " account=" + tradePortfolio.account_name +
                        " start=" + tradePortfolio.start_dt +
                        " end=" + tradePortfolio.end_dt +
                        " created=" + tradePortfolio.created_at +
                        " updated=" + tradePortfolio.updated_at);
                base = PortfolioUtils.outPath("API_" + tradePortfolio.getAccount_name()).toString();
                nameOnly = "API_" + tradePortfolio.getAccount_name();
                portfolio = Portfolio.createPortfolioFromAPI(tradePortfolio);
                runDailyLoopAndSendEmail(runtime, ibWrapper, portfolio, base, nameOnly);
            }
        } else {
            String fileName = source;
            nameOnly = Path.of(fileName).getFileName().toString();
            base = PortfolioUtils.outPath(nameOnly).toString();
            portfolio = Portfolio.createPortfolioFromFile(fileName);
            runDailyLoopAndSendEmail(runtime, ibWrapper, portfolio, base, nameOnly);
        }
    }

    private void sendPortfolioReport(String status, String runtime, IBWrapper ibWrapper) {
        assert ibWrapper != null;
        Portfolio portfolio = ibWrapper.getPortfolioManager().getPortfolio();
        String name = portfolio.getName();
        boolean neededUpdate = portfolio.neededUpdate();

        if (neededUpdate || !status.equals("Success")) {
            sendHtmlReport(runtime, status, portfolio, ibWrapper);
        } else {
            RunReport.info("No updates to portfolio: wont send email");
        }
        try {
            allErros = RunReport.getErrors();
            allWarns = RunReport.getWarns();
            RunReport.clear();
            RunReport.rotateLogs();
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.loggedWarn("Error rotating logs: " + e.getMessage());
        }
    }

    private void sendHtmlReport(String runtime, String status, Portfolio portfolio, IBWrapper ibWrapper) {
        try {
            // Collect report data
            ReportDataCollector reportData = new ReportDataCollector();
            reportData.collectFromPortfolio(portfolio);
            if (currentPlan != null) {
                reportData.collectFromPlan(currentPlan);
            }

            // Add errors and warnings from RunReport
            RunReport.getErrors().forEach(reportData::addError);
            RunReport.getWarns().forEach(reportData::addWarning);

            // Generate per-stock allocation charts with bands
            RunState runState = portfolio.getRunState();
            java.util.Map<String, String> chartPaths = generateAllocationCharts(portfolio, runState);

            // Build HTML email with multiple charts
            HtmlEmailBuilder htmlBuilder = new HtmlEmailBuilder();
            String htmlBody = htmlBuilder.buildDailyRunReportWithCharts(reportData, chartPaths.keySet());

            // Prepare attachments (log files only, charts are inline)
            List<String> attachments = new ArrayList<>();
            String portfolioLogPath = PortfolioLogManager.getLogFilePath(portfolio.getAccountName());
            if (new java.io.File(portfolioLogPath).exists()) {
                attachments.add(portfolioLogPath);
            }
            attachments.add("logs/run_report.log");

            // Build subject
            String subject = "[DSTrader][" + runtime + "] " + status + " - " + portfolio.getName() + " - " +
                    PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now());

            // Send HTML email with inline charts
            SendMail.sendHtmlMailWithInlineImages(
                    new String[]{"redacted2@users.noreply"},
                    subject,
                    htmlBody,
                    attachments.toArray(new String[0]),
                    chartPaths
            );
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.loggedWarn("Failed to send HTML report, falling back to plain text: " + e.getMessage());
            // Fallback to plain text
            sendReport(runtime, portfolio.getReasons(), status + " - " + portfolio.getName());
        }
    }

    private java.util.Map<String, String> generateAllocationCharts(Portfolio portfolio, RunState runState) {
        java.util.Map<String, String> chartPaths = new java.util.LinkedHashMap<>();
        try {
            AllocationBandChartGenerator chartGen = new AllocationBandChartGenerator();

            // Load history from RunState
            java.util.List<AllocationSnapshot> history = runState.getAllocationHistory();
            if (history != null && !history.isEmpty()) {
                RunReport.info("Generating charts from " + history.size() + " historical snapshots");
            }

            // Generate per-stock charts with bands
            for (var stock : portfolio.getStocks()) {
                String symbol = stock.getSymbol();
                String chartPath = "logs/chart-" + portfolio.getAccountName() + "-" + symbol + ".png";

                try {
                    var chart = chartGen.createStockChartFromHistory(symbol, history);
                    chartGen.saveAsPng(chart, chartPath, 600, 300);
                    chartPaths.put(symbol, chartPath);
                    RunReport.info("Generated chart for " + symbol + ": " + chartPath);
                } catch (Exception e) {
                    log.warn("Failed to generate chart for " + symbol + ": " + e.getMessage());
                }
            }
        } catch (Exception e) {
            RunReport.loggedWarn("Failed to generate allocation charts: " + e.getMessage());
        }
        return chartPaths;
    }

    private void captureAllocationSnapshot(Portfolio portfolio, RunState runState) {
        try {
            String dateStr = LocalDate.now().format(PortfolioUtils.dateDashFormatter);
            java.util.Map<String, AllocationSnapshot.StockSnapshot> stockMap = new java.util.HashMap<>();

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
            RunReport.info("Captured allocation snapshot for " + dateStr + " with " + stockMap.size() + " stocks");
        } catch (Exception e) {
            log.warn("Failed to capture allocation snapshot: " + e.getMessage());
        }
    }

    private void sendReport(String runtime, String reasons, String title) {
        try {
            String body = reasons + PortfolioUtils.loadFromFile("logs/run_report.log");
            String[] files = new String[]{"logs/dstrader.log", "logs/tws.log"};
            String subject = "[DSTrader][" + runtime + "] Daily Run - " + title + " - " +
                    PortfolioUtils.dateTimeDashFormatter.format(LocalDateTime.now());
            SendMail.sendMail(new String[]{"redacted2@users.noreply"}, subject, body, files);
        } catch (MessagingException | IOException e) {
            e.printStackTrace();
        }
    }


    private void runDailyLoopAndSendEmail(String runtime, IBWrapper ibWrapper, Portfolio portfolio, String base,
                                                    String nameOnly) {
        String status = "Failed";
        currentRuntime = runtime;
        currentPlan = null;

        // Set portfolio context for per-portfolio logging
        PortfolioLogManager.setPortfolioContext(portfolio.getAccountName());

        try {
            log.info("########################");
            log.info("### Daily run for " + portfolio.getName() + " @ " + runtime);
            log.info("########################");
            RunReport.info("Processing account " + portfolio.getAccountName()
                    + " - source " + portfolio.getSource() + " @ " + runtime);
            runDailyLoop(ibWrapper, portfolio, base, nameOnly);
            status = "Success";
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.loggedError(e);
        } finally {
            sendPortfolioReport(status, runtime, ibWrapper);
            PortfolioLogManager.clearPortfolioContext();
        }
    }

    private void runDailyLoop(IBWrapper ibWrapper, Portfolio portfolio, String base,
                             String nameOnly) throws Exception {

        String stateFileName = base + ".state";
        String datedName = nameOnly + "." + LocalDate.now().format(PortfolioUtils.dateDashFormatter);
        String beforeCSVFileName = datedName + ".before.csv";
        String beforeJsonFileName = datedName + ".before.json";
        String afterCSVFileName = datedName + ".after.csv";
        String afterJsonFileName = datedName + ".after.json";

        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.setPortfolio(portfolio);
        RunState runState = portfolioManager.getPortfolio().getRunState();
        try {
            portfolioManager.restoreState(stateFileName);
            runState = portfolioManager.getPortfolio().getRunState(); // make sure runstate is same object
            runState.setPhase(RunState.Phase.STATE_RESTORED);
        } catch (Exception e) {
            e.printStackTrace();
            RunReport.loggedWarn(e.getMessage());
        }

        ibWrapper.disconnect();
        ibWrapper.reconnect();

        runState.report();
        runState.setProcessingDateTime(LocalDateTime.now());
        portfolioManager.getPortfolio().setValidateTradingHours(!dontValidateTradingHours);

        portfolioManager.getAccountManager().updateAccountList();
        runState.setPhase(RunState.Phase.ACCOUNTS_LISTED);
        portfolioManager.getAccountManager().updateCurrentAccount();
        portfolioManager.getPriceUpdateManager().updateMissingPrices();
        runState.setPhase(RunState.Phase.ACCOUNT_UPDATED);

        // Capture allocation snapshot for historical charting
        captureAllocationSnapshot(portfolio, runState);

        portfolioManager.getPortfolio().report();
        portfolioManager.getPortfolio().exportAsCSVToOut(beforeCSVFileName);
        portfolioManager.getPortfolio().exportAsJsonToOut(beforeJsonFileName);

        if (!portfolioManager.getPortfolio().validateRebalance()) {
            String breakdown = portfolioManager.getPortfolio().getDistanceBreakdown();
            long days = portfolioManager.getPortfolio().getDaysSinceRebalance();
            RunReport.loggedWarn("PORTFOLIO IS TOO DISTANT FROM TARGET TOO SOON (rebalanced " + days + " days ago): " + breakdown);
        }

        BaseStrategy am = portfolioManager.getStrategy();
        Plan plan = null;
        if (!dontRunStrategy) {
            plan = am.runStrategy();
        }
        currentPlan = plan;

        if (runState.getPhase() != RunState.Phase.PLAN_SKIPPED) {
            if (dontUpdateAccountAfterRun) {
                runState.setPhase(RunState.Phase.ACCOUNT_UPDATE_SKIPPED_AFTER_TRADE);
            } else {
                try {
                    portfolioManager.getAccountManager().updateCurrentAccountAt(LocalTime.now().plusMinutes(1));
                    runState.setPhase(RunState.Phase.ACCOUNT_UPDATED_AFTER_TRADE);
                } catch (RunnableException e) {
                    e.printStackTrace();
                    RunReport.loggedError(e);
                }
            }
        }

        portfolioManager.exportState(stateFileName);
        ibWrapper.getOrderStatusController().report(plan);

        portfolioManager.getPortfolio().exportAsCSVToOut(afterCSVFileName);
        portfolioManager.getPortfolio().exportAsJsonToOut(afterJsonFileName);

        RunReport.finalReport(portfolio.getAccountName());
    }

}