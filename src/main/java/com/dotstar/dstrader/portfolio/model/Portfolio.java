package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.utils.PortfolioPrinter;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.currencyFormat;

public class Portfolio extends PortfolioConfig {
    static Logger log = LogManager.getLogger("Portfolio");

    private String name = "portfolio";
    protected List<StockInfo> stocks = new ArrayList<>();
    protected double totalMarketValue;
    protected double cashValue;

    private double monthlyDeposit;
    private boolean isSimulation;
    private double alertTargetDeviation = 0.1;
    private double grossPositionValue;
    private double netLiquidation;

    public double getCashValue() {
        return cashValue;
    }

    public synchronized void setCashValue(double cashValue) {
        this.cashValue = cashValue;
    }

    public synchronized void add(StockInfo stockInfo) {
        if (stockInfo != null) {
            stocks.add(stockInfo);
            stockInfo.setPortfolio(this);
        }
    }

    public final List<StockInfo> getStocks() {
        return stocks;
    }

    public synchronized double updateTotalMarketValue() {
// TODO NEED TO CHOOSE BETWEEN CALCULATE OR RECEIVE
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

    public void delete(StockInfo si) {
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

    public StockInfo getStockInfoBySymbol(String symbol) {
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getSymbol().equals(symbol)) {
                return stockInfo;
            }
        }
        return null;
    }

    public StockInfo getStockInfoById(int tickerId) {
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getId() == tickerId) {
                return stockInfo;
            }
        }
        return null;
    }

    public void resetPrices() {
        stocks.forEach(StockInfo::resetPrice);
    }

    public boolean needsUpdate() {
        return runState.isDueByDate() || needsRebalance();
    }

    public boolean needsRebalance() {
        boolean ret = false;
        double totalMarketValue = updateTotalMarketValue();
        for (StockInfo stockInfo : getStocks()) {
            ret = ret || stockInfo.needsRebalance();
        }
        if (ret) {
            log.debug("needs rebalance");
        }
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
    public void afterLoad() throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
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
        if (totalTarget != 1.0) {
            log.error("Target needs to add to 100%, found " + totalTarget);
            throw new ConfigurationException("Target needs to add to 100%, found " + totalTarget);
        }
    }

    public static Portfolio createPortfolio(String fileName) throws MissingSymbolException, ConfigurationException, IOException, CannotCreateStockInfo {
        Portfolio portfolio = PortfolioUtils.loadJsonFromFile(fileName, Portfolio.class);
        portfolio.setName(fileName);
        portfolio.afterLoad();
        return portfolio;
    }

    private void setName(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public String jsonContracts() {
        List<String> obj = stocks.stream().map(stockInfo ->
                stockInfo.getContract().symbol() + " " +
                        stockInfo.getContract().exchange() + " " +
                        stockInfo.getContract().secType()
        )
                .collect(Collectors.toList());
        return PortfolioUtils.jsonString(obj);
    }

    public String jsonStocks() {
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

    public void adjustMultipliers() {
        stocks.forEach(StockInfo::adjustMultiplier);
    }

    public RunState getRunState() {
        return runState;
    }

    public boolean validateRebalance() {
        // if there was a recent rebalance
        boolean isRebalancedRecently = getRunState().isRebalancedRecently();
        // if portfolio is % too far from expected
        double dist = distanceToTarget();
        boolean isPortfolioCloseEnough = dist < getAlertTargetDeviation();

        // we will not stop, but should report!
        // TODO Improve reporting of these error
        boolean ret = !isRebalancedRecently || isPortfolioCloseEnough;
        log.debug("validateRebalance dist=" + dist + " dev=" + getAlertTargetDeviation() + " recent=" + isRebalancedRecently +
                 " && closeEnough=" + isPortfolioCloseEnough +
                " >> " + ret);
        return ret;
    }

    private double distanceToTarget() {
        double diff = Math.abs(getCashTarget() - getCashCurrentShare());
        for (StockInfo stockInfo : stocks) {
            try {
                diff += Math.abs(stockInfo.getCurrentShare() - stockInfo.getTargetShare());
            } catch (NoPortfolioException e) {
                e.printStackTrace();
            }
        }
        return diff;
    }

    private double getCashCurrentShare() {
        updateTotalMarketValue();
        if (getTotalMarketValue() > 0) {
            return getCashValue() / getTotalMarketValue();
        } else {
            RunReport.log.error("getCashCurrentShare: NO TOTAL MARKET VALUE");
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

    public void report() {
        RunReport.log.info("### Report Portfolio " + name);
        RunReport.log.info("* Cash Value=" + currencyFormat.format(cashValue));
        RunReport.log.info("* Total Market Value=" + currencyFormat.format(totalMarketValue));

        RunReport.log.info("## RunState");
        runState.report();
        RunReport.log.info("## Positions");
        stocks.forEach(StockInfo::report);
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

    public void validateCompleteness() throws IncompleteAccountException {
        double posValue = 0;
        for (StockInfo stockInfo : stocks) {
            posValue += stockInfo.getMarketValue();
        }
        double err = 0.01;
        if (Math.abs(posValue - grossPositionValue) > err) {
            throw new IncompleteAccountException("Calculated positions value (" + currencyFormat.format(posValue) +
                    ") does not match gross positions value from tws: " + currencyFormat.format(grossPositionValue));
        } else {
            log.debug("Calculated positions value (" + currencyFormat.format(posValue) +
                    ") matches gross positions value from tws: " + currencyFormat.format(grossPositionValue));
        }
        if (Math.abs(cashValue + grossPositionValue - netLiquidation) > err) {
            throw new IncompleteAccountException("Aggregate positions value + cash (" + currencyFormat.format(cashValue + grossPositionValue)+
                    ") does not match net liquidation: " + currencyFormat.format(netLiquidation));
        } else {
            log.debug("Aggregate positions value + cash (" + currencyFormat.format(cashValue + grossPositionValue)+
                    ") matches net liquidation: " + currencyFormat.format(netLiquidation));
        }
    }
}
