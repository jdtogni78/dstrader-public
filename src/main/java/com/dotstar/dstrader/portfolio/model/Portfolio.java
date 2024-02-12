package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.setup_api.TradePortfolio;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.HTTPUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioPrinter;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
import com.ib.client.Types;
import lombok.SneakyThrows;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.currencyFormat;

public class Portfolio extends PortfolioConfig {
    static Logger log = LogManager.getLogger("Portfolio");

    private String name = "portfolio";
    protected String accountName;
    protected List<StockInfo> stocks = new ArrayList<>();
    protected double totalMarketValue;
    protected double cashValue;

    private double monthlyDeposit;
    private boolean isSimulation;
    private double alertTargetDeviation = 0.1;
    private double grossPositionValue;
    private double netLiquidation;

    // run status
    private boolean wasDueByDate;
    private boolean neededRebalance;
    private boolean wasRebalancedRecently;
    private boolean wasTooDistant;
    private boolean neededUpdate;
    private ArrayList<String> rebalanceStocks = new ArrayList<>();
    private long daysSinceRebalance;
    private String nickName;
    private String source;

    public double getCashValue() {
        return cashValue;
    }

    public synchronized void setCashValue(double cashValue) {
        this.cashValue = cashValue;
    }

    public synchronized void add(StockInfo stockInfo) throws MissingSymbolException {
        if (stockInfo != null) {
            if (getStockInfoBySymbol(stockInfo.getSymbol()) != null) {
                RunReport.loggedError("Trying to add a duplicate symbol to portfolio: " + stockInfo.getSymbol());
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

    public double getTotalMarketValue() {
        return totalMarketValue;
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

    public boolean needsUpdate() {
        wasDueByDate = runState.isDueByDate();
        neededUpdate = wasDueByDate || needsRebalance();
        return neededUpdate;
    }

    public boolean needsRebalance() {
        boolean ret = false;
        for (StockInfo stockInfo : getStocks()) {
            boolean rebalance = stockInfo.needsRebalance();
            ret = ret || rebalance;
            if (rebalance) {
                rebalanceStocks.add(stockInfo.getSymbol());
            }
        }
        if (ret) {
            log.debug("needs rebalance");
        }
        neededRebalance = ret;
        return ret;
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
            portfolio.add(si);
        }
        portfolio.afterLoad();
        return portfolio;
    }

    public static Portfolio createPortfolioFromFile(String fileName) throws MissingSymbolException, ConfigurationException, IOException, CannotCreateStockInfo {
        Portfolio portfolio = PortfolioUtils.loadJsonFromFile(fileName, Portfolio.class);
        portfolio.setName(fileName);
        portfolio.afterLoad();
        return portfolio;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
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

    public void setMonthlyDeposit(double monthlyDeposit) {
        this.monthlyDeposit = monthlyDeposit;
    }

    public double getMonthlyDeposit() {
        return monthlyDeposit;
    }

    public boolean isSimulation() {
        return isSimulation;
    }

    public void startSimulation() {
        isSimulation = true;
    }

    public synchronized void adjustMultipliers() {
        stocks.forEach(StockInfo::adjustMultiplier);
    }

    public RunState getRunState() {
        return runState;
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

    private double getCashCurrentShare() {
        updateTotalMarketValue();
        if (getTotalMarketValue() > 0) {
            return getCashValue() / getTotalMarketValue();
        } else {
            RunReport.loggedError("getCashCurrentShare: NO TOTAL MARKET VALUE");
        }
        return 0;
    }

    public double getAlertTargetDeviation() {
        return alertTargetDeviation;
    }

    public void setAlertTargetDeviation(double alertTargetDeviation) {
        this.alertTargetDeviation = alertTargetDeviation;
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

    public void setGrossPositionValue(double value) {
        this.grossPositionValue = value;
    }

    public void setNetLiquidation(double netLiquidation) {
        this.netLiquidation = netLiquidation;
    }

    public double getNetLiquidation() {
        return netLiquidation;
    }

    public synchronized void validateCompleteness() throws IncompleteAccountException {
        double calcGross = 0;
        double calcNetLiq = 0;
        for (StockInfo stockInfo : stocks) {
            log.debug("MKT Value "+stockInfo.getSymbol()+" $"+stockInfo.getMarketValue());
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

    public String getAccountName() {
        return accountName;
    }

    public void setAccountName(String accountName) {
        this.accountName = accountName;
    }

    public boolean wasDueByDate() {
        return wasDueByDate;
    }

    public boolean neededRebalance() {
        return neededRebalance;
    }

    public boolean neededUpdate() {
        return neededRebalance;
    }

    public boolean wasRebalancedRecently() {
        return wasRebalancedRecently;
    }

    public boolean wasTooDistant() {
        return wasTooDistant;
    }

    public long getDaysSinceRebalance() {
        return daysSinceRebalance;
    }

    public String getReasons() {
        StringBuilder s = new StringBuilder();
        if (wasDueByDate) s.append("Was due by date\n");
        if (wasTooDistant) s.append("Was too distant\n");
        if (neededRebalance) s.append("Needed rebalance: ").append(String.join(", ", rebalanceStocks)).append("\n");
        if (wasRebalancedRecently) s.append("Was rebalanced recently\n");
        s.append("Days since rebalance: ").append(daysSinceRebalance).append("\n");
        s.append("\n");
        return s.toString();
    }

    public void sendAssetReport(String source, String mode) throws IOException, URISyntaxException {
        String json = PortfolioUtils.jsonString(getAssetReport(source, mode));
        log.debug("Sending Asset Report: " + json);
        HTTPUtils post = new HTTPUtils();
        post.sendPost(json, mode);
        RunReport.info("Asset Report sent for " + source + " mode " + mode);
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

    public String getNickName() {
        return nickName;
    }

    public void setNickName(String nickName) {
        this.nickName = nickName;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getSource() {
        return source;
    }
}
