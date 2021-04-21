package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import static java.time.temporal.ChronoUnit.DAYS;

public class Portfolio extends PortfolioConfig {
    protected String lastRebalance = "20000101";
    protected List<StockInfo> stocks = new ArrayList<>();
    protected double totalMarketValue;
    protected double cashValue;

    protected transient LocalDate nextUpdate;
    private transient LocalDate processingDate;
    private String processingDateString;
    static Logger log = Logger.getLogger("Portfolio");

    private int nextOrderId;

    public void nextValidId(int orderId) {
        PortfolioManager.log.debug("nextValidId orderId = " + orderId);
        this.nextOrderId = orderId;
    }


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

    private synchronized void setNextUpdate(LocalDate nextUpdate) {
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

    public int getNextOrderId() throws Exception {
        if (nextOrderId == 0) {
            BooleanSupplier cond = () -> (nextOrderId == 0);
            Runnable start = () -> SimpleWrapper.mainClient().reqIds(-1);
            PortfolioUtils.waitAndRetry(cond, start);

            PortfolioManager.log.debug(jsonStocks());
            if (!cond.getAsBoolean()) {
                throw new Exception("getNextOrderId wasnt updated");
            }
        } else {
            nextOrderId++;
        }
        return nextOrderId;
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
            setLastRebalance(PortfolioUtils.dateFormatter.format(date));
        } else {
            lastRebalance = null;
        }
        calculateNextUpdate();
    }

    public void setLastRebalance(String lastRebalance) {
        this.lastRebalance = lastRebalance;
        calculateNextUpdate();
    }

    public void setProcessingDate(LocalDate processingDate) {
        this.processingDate = processingDate;
        if (processingDate != null) {
            processingDateString = PortfolioUtils.dateDashFormatter.format(processingDate);
        }
    }

    public LocalDate getProcessingDate() {
        if (processingDate == null && processingDateString != null) {
            processingDate = LocalDate.from(PortfolioUtils.dateDashFormatter.parse(processingDateString));
        }
        return processingDate;
    }
    public String getProcessingDateString() {
        return processingDateString;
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
        if (getProcessingDate() != null && getNextUpdate() != null) {
            return DAYS.between(getProcessingDate(), getNextUpdate());
        }
        return 0;
    }

    public boolean isDueByDate() {
        boolean isDue = getProcessingDate().compareTo(getNextUpdate()) >= 0;
        if (isDue) {
            log.info("isDueByDate " + getNextUpdate() + " processingDate " + getProcessingDate() + " " + isDue);
        }
        return isDue;
    }

    public void printBasics(Level level) {
        log.log(level, "BASICS cashValue=" + cashValue + " lastRebalance=" + lastRebalance + " nextUpdate=" + nextUpdate +
                " totalMarketValue=" + totalMarketValue + " proc=" + processingDateString);
        log.log(level, jsonStocks());
    }

    public Object clone() throws CloneNotSupportedException {
        Gson gson = new Gson();
        Portfolio portfolio = gson.fromJson(gson.toJson(this), Portfolio.class);
        portfolio.nextUpdate = this.nextUpdate;
        portfolio.processingDate = this.processingDate;
        portfolio.getStocks().forEach(stockInfo -> {
            stockInfo.setPortfolio(portfolio);
            stockInfo.setContract(this.getStockInfoBySymbol(stockInfo.getSymbol()).getContract());
        });
        return portfolio;
    }

    // TODO Test all fields after load
    // TODO Test all fields after clone
    public void afterLoad() throws Exception {
        stocks.remove(null);
        double totalTarget = cashTarget;
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getSymbol() != null) {
                stockInfo.afterLoad();
                stockInfo.setPortfolio(this);
                totalTarget += stockInfo.getTargetShare();
            } else {
                throw new Exception("Missing symbol");
            }
        }
        validate(totalTarget);
        calculateNextUpdate();
    }

    protected void validate(double totalTarget) throws Exception {
        validate();
        if (totalTarget != 1.0) {
            log.error("Target needs to add to 100%, found " + totalTarget);
            throw new Exception("Target needs to add to 100%, found " + totalTarget);
        }
    }

    public void calculateNextUpdate() {
        // TODO Test null lastRebalance
        if (lastRebalance != null) {
            LocalDate lastRebalance = LocalDate.parse(this.lastRebalance, PortfolioUtils.dateFormatter);
            LocalDate newYear = LocalDate.ofYearDay(lastRebalance.getYear(), 1);

            int doy = (int) DAYS.between(newYear, lastRebalance);
            int rem = doy % getRebalancePeriod();
            int left = getRebalancePeriod() - rem;
            setNextUpdate(lastRebalance.plusDays(left));

            if (getNextUpdate().getYear() > lastRebalance.getYear()) { // force jan 1st
                setNextUpdate(LocalDate.ofYearDay(getNextUpdate().getYear(), 1));
            }
        } else {
            setNextUpdate(processingDate);
        }
    }

    public static Portfolio createPortfolio(String fileName) throws Exception {
        Portfolio portfolio = PortfolioUtils.loadFromJson(fileName, Portfolio.class);
        portfolio.afterLoad();
        return portfolio;
    }

    public String jsonContracts() {
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        List<String> obj = stocks.stream().map(stockInfo ->
                stockInfo.getContract().symbol() + " " +
                        stockInfo.getContract().exchange() + " " +
                        stockInfo.getContract().secType()
        )
                .collect(Collectors.toList());
        return gson.toJson(obj);
    }

    public String jsonStocks() {
        //setPrettyPrinting().
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        List<String> json = stocks.stream().map(stockInfo -> stockInfo.json().replace('"', ' ') + " " +
                stockInfo.getMarketValue()).collect(Collectors.toList());

        return gson.toJson(json);
    }

}
