package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static java.time.temporal.ChronoUnit.DAYS;

public class Portfolio extends PortfolioConfig {
    static Logger log = LogManager.getLogger("Portfolio");

    protected String lastRebalance = "20000101";
    protected List<StockInfo> stocks = new ArrayList<>();
    protected double totalMarketValue;
    protected double cashValue;

    protected transient LocalDate nextUpdate;
    private transient LocalDateTime processingDateTime;
    private String processingDateTimeString;

    private double monthlyDeposit;
    private boolean isSimulation;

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

    public synchronized void setNextUpdate(LocalDate nextUpdate) {
        this.nextUpdate = nextUpdate;
    }

    public LocalDate getNextUpdate() {
        return nextUpdate;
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

    public String getLastRebalance() {
        return lastRebalance;
    }

    public void setLastRebalance(LocalDate date) {
        if (date != null) {
            setLastRebalance(PortfolioUtils.dateNumbersOnlyFormatter.format(date));
        } else {
            lastRebalance = null;
        }
        calculateNextUpdate();
    }

    public void setLastRebalance(String lastRebalance) {
        this.lastRebalance = lastRebalance;
        calculateNextUpdate();
    }

    public void setProcessingDateTime(LocalDateTime processingDateTime) {
        this.processingDateTime = processingDateTime;
        if (processingDateTime != null) {
            processingDateTimeString = PortfolioUtils.dateDashFormatter.format(processingDateTime);
        }
    }

    public LocalDateTime getProcessingDateTime() {
        if (processingDateTime == null && processingDateTimeString != null) {
            processingDateTime = LocalDateTime.parse(processingDateTimeString, PortfolioUtils.dateTimeDashFormatter);
        }
        return processingDateTime;
    }
    public String getProcessingDateTimeString() {
        return processingDateTimeString;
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
        return isDueByDate() || needsRebalance();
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

    public long cycleDay() {
        log.debug(getProcessingDateTime());
        log.debug(getNextUpdate());
        if (getProcessingDateTime() != null && getNextUpdate() != null) {
            return DAYS.between(getProcessingDateTime().toLocalDate(), getNextUpdate());
        }
        return 0;
    }

    public boolean isDueByDate() {
        boolean isDue = getProcessingDateTime().compareTo(getNextUpdate().atTime(10,0)) >= 0;
        if (isDue) {
            log.info("isDueByDate " + getNextUpdate() + " processingDate " + getProcessingDateTime() + " " + isDue);
        }
        RunReport.log.info("isDueByDate nextUpdate=" + getNextUpdate() + " processingDate=" + getProcessingDateTime() +
                (isDue? " IS DUE": ""));
        return isDue;
    }

    public void printBasics(Level level) {
        log.log(level, "BASICS cashValue=" + cashValue + " lastRebalance=" + lastRebalance + " nextUpdate=" + nextUpdate +
                " totalMarketValue=" + totalMarketValue + " proc=" + processingDateTimeString);
        log.log(level, jsonStocks());
    }

    public void report() {
        RunReport.log.info("PORTFOLIO REPORT START");
        RunReport.log.info("cashValue=" + cashValue);
        RunReport.log.info("lastRebalance=" + lastRebalance);
        RunReport.log.info("nextUpdate=" + nextUpdate);
        RunReport.log.info("totalMarketValue=" + totalMarketValue);
        RunReport.log.info("processingDate=" + processingDateTimeString);

        RunReport.log.info("** STOCKS");
        stocks.forEach(StockInfo::report);
        RunReport.log.info("PORTFOLIO REPORT END");
    }

    public Object clone() throws CloneNotSupportedException {
        Gson gson = new Gson();
        Portfolio portfolio = gson.fromJson(gson.toJson(this), Portfolio.class);
        portfolio.nextUpdate = this.nextUpdate;
        portfolio.processingDateTime = this.processingDateTime;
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
        calculateNextUpdate();
    }

    protected void validate(double totalTarget) throws ConfigurationException {
        validate();
        if (totalTarget != 1.0) {
            log.error("Target needs to add to 100%, found " + totalTarget);
            throw new ConfigurationException("Target needs to add to 100%, found " + totalTarget);
        }
    }

    public void calculateNextUpdate() {
        // TODO Test null lastRebalance
        if (lastRebalance != null) {
            LocalDate lastRebalance = LocalDate.parse(this.lastRebalance, PortfolioUtils.dateNumbersOnlyFormatter);
            LocalDate newYear = LocalDate.ofYearDay(lastRebalance.getYear(), 1);

            int doy = (int) DAYS.between(newYear, lastRebalance);
            int rem = doy % getRebalancePeriod();
            int left = getRebalancePeriod() - rem;
            setNextUpdate(lastRebalance.plusDays(left));

            if (getNextUpdate().getYear() > lastRebalance.getYear()) { // force jan 1st
                setNextUpdate(LocalDate.ofYearDay(getNextUpdate().getYear(), 1));
            }
        } else {
            setNextUpdate(processingDateTime.toLocalDate());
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
}
