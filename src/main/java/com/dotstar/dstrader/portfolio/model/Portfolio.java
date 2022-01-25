package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.HTTPPost;
import com.dotstar.dstrader.portfolio.utils.PortfolioPrinter;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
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
    private ArrayList rebalanceStocks = new ArrayList();
    private long daysSinceRebalance;

    public double getCashValue() {
        return cashValue;
    }

    public synchronized void setCashValue(double cashValue) {
        this.cashValue = cashValue;
    }

    public synchronized void add(StockInfo stockInfo) {
        if (stockInfo != null) {
            if (getStockInfoBySymbol(stockInfo.getSymbol()) != null) {
                RunReport.runError("Trying to add a duplicate symbol to portfolio: " + stockInfo.getSymbol());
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
            stocks.remove(si);
        }
    }
    public synchronized void delete(StockInfo si) {
        stocks.remove(si);
    }

    public double getAvailableCash() {
        return getCashValue() - getCashReserve();
    }

    public double getCashReserve() {
        updateTotalMarketValue();
        return totalMarketValue * cashReserveTarget;
    }

    public double getTotalMarketValue() {
        return totalMarketValue;
    }

    public synchronized StockInfo getStockInfoBySymbol(String symbol) {
        for (StockInfo stockInfo : stocks) {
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


    public Object clone() throws CloneNotSupportedException {
        Gson gson = new Gson();
        Portfolio portfolio = gson.fromJson(gson.toJson(this), Portfolio.class);
        portfolio.runState.restoreClone(this.runState);
        portfolio.getStocks().forEach(stockInfo -> {
            stockInfo.setPortfolio(portfolio);
            stockInfo.setContract(this.getStockInfoBySymbol(stockInfo.getSymbol()).getContract());
        });
        return portfolio;
    }

    // TODO Test all fields after load
    // TODO Test all fields after clone
    public synchronized void afterLoad() throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        stocks.remove(null);
        double totalTarget = cashTarget;
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getSymbol() != null) {
                stockInfo.afterLoad();
                stockInfo.setPortfolio(this);
                totalTarget += stockInfo.getTargetShare();
            } else {
                throw new MissingSymbolException("Missing symbol");
            }
        }
        validate(totalTarget);
        runState.calculateNextUpdate();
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

    public static Portfolio createPortfolio(String fileName) throws MissingSymbolException, ConfigurationException, IOException, CannotCreateStockInfo {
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
        List<String> obj = stocks.stream().map(stockInfo -> PortfolioUtils.contractString(stockInfo.getContract()))
                .collect(Collectors.toList());
        return PortfolioUtils.jsonString(obj);
    }

    public synchronized String jsonStocks() {
        //setPrettyPrinting().
        List<String> json = stocks.stream().map(stockInfo -> PortfolioUtils.jsonString(stockInfo).replace('"', ' ') + " " +
                stockInfo.getMarketValue()).collect(Collectors.toList());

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
            RunReport.runError("getCashCurrentShare: NO TOTAL MARKET VALUE");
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
        log.log(level, "BASICS cashValue=" + cashValue  +
                " totalMarketValue=" + totalMarketValue);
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
        RunReport.log.info("### Report Portfolio " + name);
        RunReport.log.info("* Cash Value=" + currencyFormat.format(cashValue));
        RunReport.log.info("* Total Market Value=" + currencyFormat.format(totalMarketValue));

        RunReport.log.info("## RunState");
        runState.report();
        RunReport.log.info("## Positions");
        stocks.forEach(StockInfo::report);
        RunReport.log.info("### Report Finished");
    }

    public synchronized void reportValue() {
        RunReport.log.info("### Report Portfolio " + name);
        RunReport.log.info("## Value");
        RunReport.log.info("Cash," + currencyFormat.format(cashValue));
        RunReport.log.info("Market Value," + currencyFormat.format(totalMarketValue));
        stocks.forEach(StockInfo::reportCSV);
        RunReport.log.info("### Report Finished");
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
        double posValue = 0;
        for (StockInfo stockInfo : stocks) {
            log.debug("MKT Value "+stockInfo.getSymbol()+" $"+stockInfo.getMarketValue());
            posValue += stockInfo.getMarketValue();
        }

        double err = grossPositionValue/100.0; // 1% off is ok
        log.debug("err="+err);
        if (Math.abs(posValue - grossPositionValue) > err) {
            report();
            throw new IncompleteAccountException("Calculated positions value (" + currencyFormat.format(posValue) +
                    ") does not match gross positions value from TWS: " + currencyFormat.format(grossPositionValue));
        } else {
            RunReport.log.info("Calculated positions value (" + currencyFormat.format(posValue) +
                    ") matches gross positions value from TWS: " + currencyFormat.format(grossPositionValue));
        }

        err = netLiquidation/100.0; // 1% off is ok
        log.debug("err="+err);
        if (Math.abs(cashValue + grossPositionValue - netLiquidation) > err) {
            throw new IncompleteAccountException("Aggregate positions value + cash (" +
                    currencyFormat.format(cashValue + grossPositionValue)+
                    ") does not match net liquidation: " +
                    currencyFormat.format(netLiquidation));
        } else {
            RunReport.log.info("Aggregate positions value + cash (" + currencyFormat.format(cashValue + grossPositionValue)+
                    ") matches net liquidation: " + currencyFormat.format(netLiquidation));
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
        if (neededRebalance) s.append("Needed rebalance: " + String.join(", ", rebalanceStocks) + "\n");
        if (wasRebalancedRecently) s.append("Was rebalanced recently\n");
        s.append("Days since rebalance: " + daysSinceRebalance + "\n");
        s.append("\n");
        return s.toString();
    }

    public void sendAssetReport(String code, boolean withPositions) throws IOException, URISyntaxException {
        String json = PortfolioUtils.jsonString(getAssetReport(withPositions));
        log.debug("Send Asset Report: " + json);
        HTTPPost post = new HTTPPost();
        post.sendPost(code, json);
    }

    public Map<String, Object> getAssetReport(boolean withPositions) throws IOException {
        Map<String, Object> mainData = new HashMap<>();
        String asOf = PortfolioUtils.dateTimeIsoFormatter.format(getRunState().getProcessingDateTime());
        mainData.put("timestamp", asOf);

        Map<String, Object> data = new HashMap<>();
        mainData.put("symbols", data);
        if (withPositions) {
            data.put("CASH", new HashMap<>(Map.of("position", cashValue)));
        }

        for (StockInfo stockInfo : stocks) {
            String price = String.format("%.2f", stockInfo.getPrice());
            String position = String.format("%.8f", stockInfo.getPosition());
            String type = stockInfo.getType().name();
            if (withPositions && stockInfo.getPosition() != 0) {
                data.put(stockInfo.getSymbol(), new HashMap<>(Map.of(
                        "price", price,
                        "position", position,
                        "type", type
                )));
            } else {
                data.put(stockInfo.getSymbol(), new HashMap<>(Map.of(
                        "price", price,
                        "type", type
                )));
            }
        }

        return mainData;
    }
}
