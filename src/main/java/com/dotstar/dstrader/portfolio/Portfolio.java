package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.apache.log4j.Logger;

import java.io.File;
import java.io.FileReader;
import java.io.Reader;
import java.net.URL;
import java.time.LocalDate;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import static java.lang.Thread.sleep;

public class Portfolio implements Cloneable {
    private static Portfolio mainPortfolio;

    private double cashReserveTarget;
    private double cashTarget;

    private int rebalancePeriod;
    private String lastRebalance = "20000101";

    private List<StockInfo> stocks = new ArrayList<>();

    private double totalMarketValue;
    private double cashValue;

    private Set<Integer> errors = new HashSet<>();
    private int nextOrderId;

    private transient final PriceUpdateManager priceUpdateManager;
    private transient final AccountManager accountManager;
    private transient final AdjustmentManager adjustmentManager;
    private transient final HistoryManager historyManager;

    private transient LocalDate nextUpdate;
    private transient LocalDate processingDate;
    static Logger log = Logger.getLogger("Portfolio");

    public Portfolio(boolean isMain) {
        if (mainPortfolio == null || isMain) {
            mainPortfolio = this;
        }

        priceUpdateManager = new PriceUpdateManager(this);
        accountManager = new AccountManager(this);
        adjustmentManager = new AdjustmentManager(this);
        historyManager = new HistoryManager(this);
    }

    public Portfolio() {
        this(false);
    }

    public void makeMain() {
        mainPortfolio = this;
    }

    public int getRebalancePeriod() {
        return rebalancePeriod;
    }

    public void setRebalancePeriod(int rebalancePeriod) {
        this.rebalancePeriod = rebalancePeriod;
    }

    public static Portfolio createPortfolio(String fileName) throws Exception {
        URL resource = Portfolio.class.getClassLoader().getResource(fileName);
        if (resource == null) {
//            System.out.println("resource = " + resource.getPath());
            throw new IllegalArgumentException("file not found! "+fileName);
        } else {
            File file = new File(resource.toURI());

            Gson gson = new Gson();
            Reader reader = new FileReader(file);
            Portfolio p = gson.fromJson(reader, Portfolio.class);
            reader.close();
            p.afterLoad();
            return p;
        }
    }

    public void afterLoad() throws Exception {
        stocks.remove(null);
        double totalTarget = cashTarget;
        for (StockInfo stockInfo : stocks) {
            if (stockInfo.getSymbol() != null) {
                stockInfo.afterLoad();
                totalTarget += stockInfo.getTargetShare();
            } else {
                throw new Exception("Missing symbol");
            }
        }
        if (totalTarget != 1.0) {
            log.error("Target needs to add to 100%, found " + totalTarget);
            throw new Exception("Target needs to add to 100%, found " + totalTarget);
        }
        if (cashTarget < cashReserveTarget) {
            log.error("Cash reserve (" + cashReserveTarget + ") must be smaller than target: " + cashTarget);
            throw new Exception("Cash reserve (" + cashReserveTarget + ") must be smaller than target: " + cashTarget);
        }
        adjustmentManager.afterLoad();
    }

    public static Portfolio mainPortfolio() {
        return mainPortfolio;
    }

    public void nextValidId(int orderId) {
        log.debug("nextValidId orderId = " + orderId);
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
        }
    }

    public synchronized void setNextUpdate(LocalDate nextUpdate) {
        this.nextUpdate = nextUpdate;
    }

    public LocalDate getNextUpdate() {
        return this.nextUpdate;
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
        stocks.forEach(stockInfo -> stockInfo.setCurrentShare(totalMarketValue == 0? 0 : stockInfo.getMarketValue()/totalMarketValue));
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

            log.debug(jsonStocks());
            if (!cond.getAsBoolean()) {
                throw new Exception("getNextOrderId wasnt updated");
            }
        } else {
            nextOrderId++;
        }
        return nextOrderId;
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
        List<String> json = stocks.stream().map(stockInfo -> stockInfo.json().replace('"',' ')+" "+
                stockInfo.getMarketValue()).collect(Collectors.toList());

        return gson.toJson(json);
    }

    public void delete(StockInfo si) {
        stocks.remove(si);
    }

    public boolean hasError(int id) {
        return errors.contains(id);
    }

    public void error(int id, int errorCode, String errorMsg) {
        errors.add(id);
        log.debug("id = " + id + ", errorCode = " + errorCode + ", errorMsg = " + errorMsg);
    }



    public double getAvailableCash() {
        return getCashValue() - getCashReserve();
    }

    public double getCashReserveTarget() {
        return cashReserveTarget;
    }

    public double getCashReserve() {
        updateTotalMarketValue();
        return totalMarketValue * cashReserveTarget;
    }

    public void setCashReserveTarget(double cashReserveTarget) {
        this.cashReserveTarget = cashReserveTarget;
    }

    public double getCashTarget() {
        return cashTarget;
    }

    public void setCashTarget(double cashTarget) {
        this.cashTarget = cashTarget;
    }

    public String getLastRebalance() {
        return lastRebalance;
    }

    public void setLastRebalance(String lastRebalance) {
        this.lastRebalance = lastRebalance;
        getAdjustmentManager().calculateNextUpdate();
    }

    public void setProcessingDate(LocalDate processingDate) {
        this.processingDate = processingDate;
    }

    public LocalDate getProcessingDate() {
        return processingDate;
    }

    public PriceUpdateManager priceUpdateManager() {
        return priceUpdateManager;
    }

    public AccountManager accountManager() {
        return accountManager;
    }

    public AdjustmentManager getAdjustmentManager() {
        return adjustmentManager;
    }

    public HistoryManager getHistoryManager() {
        return historyManager;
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

    public void startSimulation() {
        getAdjustmentManager().setExecutor(new SimulatedOrderExecutor(this));
    }

    public void printBasics() {
        log.info("BASICS cashValue=" + cashValue + " lastRebalance=" + lastRebalance + " nextUpdate=" + nextUpdate +
                " totalMarketValue=" + totalMarketValue);
        log.info(jsonStocks());
    }

    public Object clone() throws CloneNotSupportedException {
        Object clone = super.clone();
        Gson gson = new Gson();
        return gson.fromJson(gson.toJson(this), Portfolio.class);
    }

    public double getTotalMarketValue() {
        return totalMarketValue;
    }
}
