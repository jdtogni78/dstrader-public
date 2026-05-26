package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.HTTPUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioPrinter;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
import com.ib.client.Types;
import lombok.Getter;
import lombok.Setter;
import lombok.SneakyThrows;
import lombok.experimental.Accessors;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.currencyFormat;

public class Portfolio extends PortfolioConfig {
    static Logger log = LogManager.getLogger("Portfolio");

    @Getter @Setter private String name = "portfolio";
    @Getter @Setter protected String accountName;
    final protected List<StockInfo> stocks = new ArrayList<>();
    @Getter protected double totalMarketValue;
    @Getter protected double cashValue;

    @Getter @Setter private double monthlyDeposit;
    @Getter @Setter private boolean isSimulation;
    @Getter @Setter private double alertTargetDeviation = 0.1;
    @Getter @Setter private double grossPositionValue;
    @Getter @Setter private double netLiquidation;

    // run status
    @Getter private boolean wasRebalancedRecently;
    @Getter private boolean wasTooDistant;
    @Setter @Getter @Accessors(fluent = true) private boolean neededUpdate;
    @Getter private long daysSinceRebalance;

    @Setter @Getter private String nickName;
    @Setter @Getter private String source;
    private final List<String> reasons = new ArrayList<>();
    @Getter @Setter private int lookbackDays = 0;
    @Getter @Setter protected Map<String, Map<Double, LevelInfo>> levels;

    public synchronized void setCashValue(double cashValue) {
        this.cashValue = cashValue;
    }

    public synchronized void addStock(StockInfo stockInfo) throws MissingSymbolException {
        if (stockInfo != null) {
            // Check for duplicate by symbol AND type to allow same symbol with different types
            // (e.g., BTC crypto vs BTC Grayscale ETF stock)
            if (getStockInfoBySymbolAndType(stockInfo.getSymbol(), stockInfo.getType()) != null) {
                RunReport.loggedError("Trying to add a duplicate symbol/type to portfolio: "
                        + stockInfo.getSymbol() + "/" + stockInfo.getType());
            } else {
                stocks.add(stockInfo);
                stockInfo.setPortfolio(this);
            }
        }
    }

    public synchronized final List<StockInfo> getStocks() {
        return stocks;
    }

    public synchronized double updateTotalMarketValue() {
        double ret = getCashValue();
        for (StockInfo stockInfo : stocks) {
            ret += stockInfo.getMarketValue();
        }
        setTotalMarketValue(ret);
        return totalMarketValue;
    }

    private synchronized void setTotalMarketValue(double totalMarketValue) {
        this.totalMarketValue = totalMarketValue;
    }

    public synchronized void deleteAllStocks() {
        Object[] tmp = stocks.toArray();
        for (Object si: tmp) {
            stocks.remove((StockInfo) si);
        }
    }
    public synchronized void delete(StockInfo si) {
        stocks.remove(si);
    }

    public double getCashTargetValue() {
        updateTotalMarketValue();
        return cashTarget * totalMarketValue;
    }

    public double getCashAvailableForTrades() {
        double maxCashLastYear = shouldUseMaxCashLastYear() ? getMaxCashLastYear() : 0;
        double available = Math.max(0, getCashValue() -
                Math.max(getCashReserve() + getCashTargetValue(), maxCashLastYear)
        );

        // log all values
//        log.debug("cashValue: " + getCashValue());
//        log.debug("cashReserve: " + getCashReserve());
//        log.debug("cashTargetValue: " + getCashTargetValue());
//        log.debug("maxCashLastYear: " + maxCashLastYear);
//        log.debug("available: " + available);
        return available;
    }

    public double getCashReserve() {
        updateTotalMarketValue();
        return totalMarketValue * cashReserveTarget;
    }

    public synchronized StockInfo getStockInfoBySymbol(String symbol) throws MissingSymbolException {
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getSymbol() == null) {
                throw new MissingSymbolException("Missing symbol");
            }
            if (stockInfo.getSymbol().equals(symbol)) {
                return stockInfo;
            }
        }
        return null;
    }

    /**
     * Lookup by symbol and secType to distinguish instruments with same symbol but different types
     * (e.g., BTC crypto vs BTC Grayscale ETF)
     */
    public synchronized StockInfo getStockInfoBySymbolAndType(String symbol, Types.SecType secType) throws MissingSymbolException {
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getSymbol() == null) {
                throw new MissingSymbolException("Missing symbol");
            }
            if (stockInfo.getSymbol().equals(symbol) && stockInfo.getType() == secType) {
                return stockInfo;
            }
        }
        return null;
    }

    public synchronized StockInfo getStockInfoById(int tickerId) {
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getId() == tickerId) {
                return stockInfo;
            }
        }
        return null;
    }

    public synchronized void resetPrices() {
        stocks.forEach(StockInfo::resetPrice);
    }

    @SuppressWarnings("MethodDoesntCallSuperMethod")
    @SneakyThrows
    public Object clone() throws CloneNotSupportedException {
//        super.clone(); >> java.lang.CloneNotSupportedException: com.dotstar.dstrader.portfolio.model.Portfolio
        Gson gson = new Gson();
        Portfolio portfolio = gson.fromJson(gson.toJson(this), Portfolio.class);
        portfolio.runState.restoreClone(this.runState);
        for (StockInfo stockInfo : portfolio.getStocks()) {
            stockInfo.setPortfolio(portfolio);
            stockInfo.setContract(this.getStockInfoBySymbol(stockInfo.getSymbol()).getContract());
        }
        return portfolio;
    }

    // TODO Test all fields after load
    // TODO Test all fields after clone
    public synchronized void afterLoad() throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        stocks.remove(null);
        double totalTarget = cashTarget;
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getSymbol() != null) {
                stockInfo.afterLoad(true);
                stockInfo.setPortfolio(this);
                totalTarget += stockInfo.getTargetShare();
            } else {
                throw new MissingSymbolException("Missing symbol");
            }
        }
        validate(totalTarget);
        validateSetup();
        runState.calculateNextUpdate();
    }

    public void validateSetup() throws ConfigurationException {
        super.validateSetup();
        if (accountName       == null)
            throw new ConfigurationException("Missing accountName for " + this.name);
        if (cashTarget        <= 0.0)
            throw new ConfigurationException("cashTarget cannot be zero or negative (" + cashTarget + ") for " + this.name);
        if (cashReserveTarget <= 0.0)
            throw new ConfigurationException("cashReserveTarget cannot be zero or negative (" + cashReserveTarget + ") for " + this.name);
    }

    protected void validate(double totalTarget) throws ConfigurationException {
        validate();
        if (Math.abs(totalTarget - 1.0) > 0.01) {
            String msg = "Target needs to add to 100%, found " +
                    PortfolioUtils.percentFormat.format(totalTarget);
            log.error(msg);
            throw new ConfigurationException(msg);
        }
    }

    public static Portfolio createPortfolioFromAPI(TradePortfolio tradePortfolioAPI) throws ConfigurationException, MissingSymbolException, CannotCreateStockInfo {
        Portfolio portfolio = new Portfolio();
        portfolio.setName("API_" + tradePortfolioAPI.getAccount_name());
        portfolio.setCashTarget(tradePortfolioAPI.cash_target);
        portfolio.setCashReserveTarget(tradePortfolioAPI.cash_reserve_target);
        portfolio.setMaxSingleOrder(tradePortfolioAPI.max_single_order);
        portfolio.setAccountName(tradePortfolioAPI.account_name);
        portfolio.setNickName(tradePortfolioAPI.nickname);
        portfolio.setMinimumOrder(tradePortfolioAPI.minimum_order);
        portfolio.setStrategyName(tradePortfolioAPI.strategy_name);
        portfolio.setMaxCashLastYear(tradePortfolioAPI.max_cash_last_year);
        portfolio.setMode(tradePortfolioAPI.mode);
        portfolio.setSource(tradePortfolioAPI.source);

        portfolio.runState.setRebalancePeriod(tradePortfolioAPI.rebalance_period);

        for(TradePortfolio.Item item: tradePortfolioAPI.items) {
            Types.SecType type;
            try {
                type = Types.SecType.valueOf(item.type);
            } catch (Exception e) {
                throw new ConfigurationException(e);
            }
            StockInfo si = StockInfo.builder()
                    .symbol(item.symbol)
                    .type(type)
                    .targetShare(item.target_share)
                    .deviationTrigger(item.deviation_trigger)
                    .build();
            portfolio.addStock(si);
        }
        portfolio.afterLoad();
        return portfolio;
    }

    public static Portfolio createPortfolioFromFile(String fileName) throws MissingSymbolException, ConfigurationException, IOException, CannotCreateStockInfo {
        Portfolio portfolio = PortfolioUtils.loadJsonFromFile(fileName, Portfolio.class);
        portfolio.setName(Paths.get(fileName).getFileName().toString());
        portfolio.afterLoad();
        return portfolio;
    }

    public synchronized String jsonContracts() {
        List<String> obj = stocks.stream().map(stockInfo -> {
                    try {
                        return PortfolioUtils.contractString(stockInfo.getContract());
                    } catch (CannotCreateStockInfo e) {
                        e.printStackTrace();
                        return null;
                    }
                }).collect(Collectors.toList());
        return PortfolioUtils.jsonString(obj);
    }

    public synchronized String jsonStocks() {
//        List<String> json = stocks.stream()
//                .map(stockInfo -> PortfolioUtils.jsonString(stockInfo)
//                        .replace('"', ' ') + ", mktValue:" +
//                        stockInfo.getMarketValue())
//                        .collect(Collectors.toList());
        List<String> json = stocks.stream()
                .map(stockInfo -> "symbol:" + stockInfo.getSymbol() + ", mktValue:" +
                        stockInfo.getMarketValue()  )
                .collect(Collectors.toList());

        return PortfolioUtils.jsonString(json);
    }

    public void startSimulation() {
        isSimulation = true;
    }

    public synchronized void adjustMultipliers() {
        stocks.forEach(StockInfo::adjustMultiplier);
    }

    public boolean validateRebalance() throws NoPortfolioException {
        // if there was a recent rebalance
        wasRebalancedRecently = getRunState().isRebalancedRecently();
        daysSinceRebalance = getRunState().daysSinceRebalance();
        // if portfolio is % too far from expected
        double dist = distanceToTarget();
        wasTooDistant = dist >= getAlertTargetDeviation();

        // we will not stop, but should report!
        // TODO Improve reporting of these error
        boolean ret = !wasRebalancedRecently || !wasTooDistant;
        log.debug("validateRebalance dist=" + dist +
                " days=" + daysSinceRebalance +
                " dev=" + getAlertTargetDeviation() +
                " recent=" + wasRebalancedRecently +
                 " && tooDistant=" + wasTooDistant +
                " >> " + ret);
        return ret;
    }

    private synchronized double distanceToTarget() throws NoPortfolioException {
        double diff = Math.abs(getCashTarget() - getCashCurrentShare());
        for (StockInfo stockInfo : stocks) {
            diff += Math.abs(stockInfo.getCurrentShare() - stockInfo.getTargetShare());
        }
        return diff;
    }

    /**
     * Get detailed breakdown of distance to target for each position.
     * Returns a formatted string showing which positions are off-target.
     */
    public synchronized String getDistanceBreakdown() throws NoPortfolioException {
        StringBuilder sb = new StringBuilder();
        double cashDiff = getCashCurrentShare() - getCashTarget();
        sb.append(String.format("CASH: %.1f%% (target %.1f%%, diff %+.1f%%)",
                getCashCurrentShare() * 100, getCashTarget() * 100, cashDiff * 100));

        for (StockInfo stockInfo : stocks) {
            double diff = stockInfo.getCurrentShare() - stockInfo.getTargetShare();
            if (Math.abs(diff) > 0.01) { // Only show if > 1% off
                sb.append(String.format(", %s: %.1f%% (target %.1f%%, diff %+.1f%%)",
                        stockInfo.getSymbol(),
                        stockInfo.getCurrentShare() * 100,
                        stockInfo.getTargetShare() * 100,
                        diff * 100));
            }
        }
        return sb.toString();
    }

    public double getCashCurrentShare() {
        updateTotalMarketValue();
        if (getTotalMarketValue() > 0) {
            return getCashValue() / getTotalMarketValue();
        } else {
            RunReport.loggedError("getCashCurrentShare: NO TOTAL MARKET VALUE");
        }
        return 0;
    }

    public void exportAsJsonToOut(String fileName) throws IOException, URISyntaxException {
        log.debug("exportAsJsonToOut " + fileName);
        PortfolioUtils.exportAsJSONToOut(fileName, this);
    }

    public void printBasics(Level level) {
        log.log(level, "BASICS cashValue=" + currencyFormat.format(cashValue)
                + " totalMarketValue=" + currencyFormat.format(totalMarketValue)
                + " maxCashLastYear=" + currencyFormat.format(getMaxCashLastYear())
        );
        log.log(level, jsonStocks());
    }

    public void exportAsCSVToOut(String fileName) throws IOException, URISyntaxException {
        log.debug("exportAsCSVToOut " + fileName);
        PortfolioPrinter printer = new PortfolioPrinter();
        printer.createHeaders(this);
        printer.createCsv(fileName);
        printer.createRow(this);
        printer.flush();
    }

    public synchronized void report() {
        RunReport.info("### Report Portfolio " + name);
        RunReport.info("* Account Name=" + accountName);
        RunReport.info("* Cash Value=" + currencyFormat.format(cashValue));
        RunReport.info("* Total Market Value=" + currencyFormat.format(totalMarketValue));

        RunReport.info("## RunState");
        runState.report();
        RunReport.info("## Positions");
        stocks.forEach(StockInfo::report);
        RunReport.info("### Report Finished");
    }

    public synchronized void reportValue() {
        RunReport.info("### Report Portfolio " + name);
        RunReport.info("## Value");
        RunReport.info("Cash," + currencyFormat.format(cashValue));
        RunReport.info("Market Value," + currencyFormat.format(totalMarketValue));
        stocks.forEach(StockInfo::reportCSV);
        RunReport.info("### Report Finished");
    }

    public synchronized void validateCompleteness() throws IncompleteAccountException {
        double calcGross = 0;
        double calcNetLiq = 0;
        for (StockInfo stockInfo : stocks) {
            log.debug("MKT Value "+stockInfo.getSymbol()+" ("+stockInfo.getType()+") $"+stockInfo.getMarketValue());
            double value = stockInfo.getMarketValue();
            calcGross += Math.abs(value); // TODO: Negative positions on test account are added as positive?!?!
            calcNetLiq += value;
        }

        double err = grossPositionValue/100.0; // 1% off is ok
        log.debug("err="+err);
        String message = "Calculated gross positions value ("
                + currencyFormat.format(calcGross)
                + ") and gross positions value from TWS ("
                + currencyFormat.format(grossPositionValue) + ") ";
        if (Math.abs(calcGross - grossPositionValue) > err) {
            report();
            throw new IncompleteAccountException(message + "do not match");
        } else {
            RunReport.info(message + "match");
        }

        err = netLiquidation/100.0; // 1% off is ok
        log.debug("err="+err);
        message = "Calculated net liquidation value ("
                + currencyFormat.format(calcNetLiq) + ") + cash ("
                + currencyFormat.format(cashValue) + ") (total "
                + currencyFormat.format(cashValue + calcNetLiq)
                + ") and TWS net liquidation ("
                + currencyFormat.format(netLiquidation) + ") ";
        if (Math.abs(cashValue + calcNetLiq - netLiquidation) > err) {
            throw new IncompleteAccountException(message + "do not match");
        } else {
            RunReport.info(message + "match");
        }
    }

    public String getReasons() {
        StringBuilder s = new StringBuilder();
        if (neededUpdate) s.append("Needed update\n");
        reasons.forEach((str) -> s.append(str + "\n"));
        if (wasTooDistant) s.append("Was too distant\n");
        if (wasRebalancedRecently) s.append("Was rebalanced recently\n");
        s.append("Days since rebalance: ").append(daysSinceRebalance).append("\n");
        s.append("\n");
        return s.toString();
    }

    public void sendAssetReport(String source, String mode) throws IOException, URISyntaxException {
        if (source == null || source.isEmpty()) {
            RunReport.info("Skipping Asset Report - no source configured for this portfolio");
            return;
        }
        // Skip sending price reports when all prices are zero (indicates failed data fetch)
        if (mode.equals("price") && hasAllZeroPrices()) {
            RunReport.loggedWarn("Skipping Asset Report - all prices are zero (data fetch likely failed)");
            return;
        }
        String json = PortfolioUtils.jsonString(getAssetReport(source, mode));
        log.debug("Sending Asset Report: " + json);
        HTTPUtils post = new HTTPUtils();
        post.sendPost(json, mode);
        RunReport.info("Asset Report sent for " + source + " mode " + mode);
    }

    /**
     * Check if all stock prices are zero (indicates failed data fetch)
     */
    public boolean hasAllZeroPrices() {
        if (stocks.isEmpty()) {
            return true;
        }
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getPrice() > 0) {
                return false;
            }
        }
        return true;
    }

    public Map<String, Object> getAssetReport(String source, String mode) {
        Map<String, Object> mainData = new HashMap<>();
        String asOf = PortfolioUtils.dateTimeIsoFormatter.format(getRunState().getProcessingDateTime());
        mainData.put("timestamp", asOf);
        mainData.put("source", source);

        List<Object> data = new ArrayList<>();
        mainData.put("symbols", data);
        if (mode.equals("position")) {
            data.add(new HashMap<>(Map.of(
                    "name", "CASH",
                    "type", "CSH",
                    "position", cashValue)));
        }

        for (StockInfo stockInfo : stocks) {
            addAssetForStockInfo(mode, data, stockInfo);
        }

        return mainData;
    }

    private void addAssetForStockInfo(String mode, List<Object> data, StockInfo stockInfo) {
        String type = stockInfo.getType().name();
        String value;

        if (mode.equals("position")) {
            if (stockInfo.getPosition() != 0) {
                value = String.format("%.8f", stockInfo.getPosition());
                data.add(new HashMap<>(Map.of(
                        "name", stockInfo.getSymbol(),
                        "position", value,
                        "type", type
                )));
            }
        } else {
            value= String.format("%.2f", stockInfo.getPrice());
            data.add(new HashMap<>(Map.of(
                    "name", stockInfo.getSymbol(),
                    "price", value,
                    "type", type
            )));
        }
    }

    public void addReason(String s) {
        reasons.add(s);
    }

    public void reset() {
        super.reset();
        stocks.clear();
        totalMarketValue = 0.0;
        cashValue = 0;
        grossPositionValue = 0;
        netLiquidation = 0;
        wasRebalancedRecently = false;
        wasTooDistant = false;
        daysSinceRebalance = 0;
        neededUpdate = false;
        lookbackDays = 0;
        reasons.clear();
    }
}
