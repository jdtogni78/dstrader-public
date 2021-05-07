package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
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

public class Portfolio extends PortfolioConfig {
    static Logger log = LogManager.getLogger("Portfolio");

    private String name = "portfolio";
    protected List<StockInfo> stocks = new ArrayList<>();
    protected double totalMarketValue;
    protected double cashValue;

    private double monthlyDeposit;
    private boolean isSimulation;
    private double alertTargetDeviation = 0.1;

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


    public void printBasics(Level level) {
        log.log(level, "BASICS cashValue=" + cashValue  +
                " totalMarketValue=" + totalMarketValue);
        log.log(level, jsonStocks());
    }

    public void exportAsCSVToOut(String fileName) throws IOException, URISyntaxException {
        PortfolioPrinter printer = new PortfolioPrinter();
        printer.createHeaders(this);
        printer.createCsv(fileName);
        printer.createRow(this);
        printer.flush();
    }

    public void report() {
        RunReport.log.info("PORTFOLIO REPORT START");
        RunReport.log.info("cashValue=" + cashValue);
//        RunReport.log.info("lastRebalance=" + lastRebalance);
        RunReport.log.info("totalMarketValue=" + totalMarketValue);

        RunReport.log.info("** RunState");
        runState.report();
        RunReport.log.info("** STOCKS");
        stocks.forEach(StockInfo::report);
        RunReport.log.info("PORTFOLIO REPORT END");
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
        portfolio.afterLoad();
        return portfolio;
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

    public void exportAsJsonToOut(String afterJsonFileName) throws IOException, URISyntaxException {
        PortfolioUtils.exportAsJSONToOut(afterJsonFileName, this);
    }
}
