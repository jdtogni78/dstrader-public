package com.dotstar.dstrader.portfolio.orders;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.time.LocalDateTime;
import static java.time.temporal.ChronoUnit.DAYS;

import java.util.HashMap;
import java.util.Map;

import com.dotstar.dstrader.portfolio.model.LevelInfo;

import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.LinearRegression;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Order;

import lombok.Getter;

public class LinearRegressionStrategy extends BaseStrategy {
    static Logger log = LogManager.getLogger("LinearRegressionStrategy");
    static String dirPrefix = "out/runc_";
    public static final String NAME = "LinearRegression";

    private final int maxHistoryDays;
    private final double minOrderValue;
    @Getter
    private final Map<String, Map<Double, LevelInfo>> levels;
    // private final Map<String, Order> orders;
    private final double allowedDiffPct;
    private final PortfolioManager portfolioManager;
    private HistoryManager hm;
    private File outputFile;
    private FileOutputStream outputStream;
    private int runId;

    public LinearRegressionStrategy(PortfolioManager portfolioManager, int runId) {
        this(portfolioManager, new HistoryManager(portfolioManager), runId);
    }
    
    public LinearRegressionStrategy(PortfolioManager portfolioManager, HistoryManager historyManager, int runId) {
        this.runId = runId;
        this.portfolioManager = portfolioManager;
        setPortfolio(portfolioManager.getPortfolio());
        IBWrapper ibWrapper = portfolioManager.getIbWrapper();
        this.executor = new IBOrderExecutor(ibWrapper);
        this.orderStatusController = ibWrapper.getOrderStatusController();
        this.hm = historyManager;

        Portfolio portfolio = portfolioManager.getPortfolio();
        this.maxHistoryDays = portfolio.getLookbackDays();
        this.minOrderValue = portfolio.getMinimumOrder();
        // this.orders = new HashMap<>();
        this.allowedDiffPct = 0.02;

        Map<String, Map<Double, LevelInfo>> levels1;
        levels1 = portfolio.getLevels();
        if (levels1 == null) levels1 = new HashMap<>();
        this.levels = levels1;

        try {
            // create the out directory if it doesn't exist
            File outDir = new File("out");
            if (!outDir.exists()) {
                outDir.mkdirs();
            }

            this.outputFile = new File(getBaseDir() + "/run_details_" + ibWrapper.getClientId() + "_" + runId + ".csv");
            if (!outputFile.exists()) {
                outputFile.getParentFile().mkdirs();
            }
            this.outputStream = new FileOutputStream(outputFile);
        String header = "client_id,run_id,symbol,alt_symbol,date,price,expected_price,alt_price,cash,value,market_value,pct,desired_pct,desired_position,position,alt_position,alt_value,order_action,order_symbol,order_quantity\n";
                outputStream.write(header.getBytes(UTF_8));
        } catch (IOException ex) {
            log.error("Error writing header to output file", ex);
        }
    }

    private String getBaseDir() {
        return dirPrefix + portfolioManager.getIbWrapper().getClientId();
    }

    @Override
    public void close() {
        try {
            outputStream.close();
        } catch (IOException e) {
            log.error("Error closing output file", e);
        }
    }
    
    public void addLevel(String symbol, double triggerPct, double positionPct, double portfolioPct, String altSymbol) {
        log.info("Adding level {} - {} - {} - {} - {}", symbol, triggerPct, positionPct, portfolioPct, altSymbol);
        levels.computeIfAbsent(symbol, k -> new HashMap<>())
              .put(triggerPct, new LevelInfo(triggerPct, positionPct, portfolioPct, altSymbol));
    }

    public void removeLevel(String symbol, double triggerPct) {
        if (levels.containsKey(symbol)) {
            levels.get(symbol).remove(triggerPct);
        }
    }

    public void removeSymbol(String symbol) {
        levels.remove(symbol);
    }

    public long convertDateToDays(LocalDateTime startDate, LocalDateTime date) {
        return DAYS.between(startDate, date);
    }

    @Override
    public Plan createTradingPlan(boolean dueByDate) throws Exception {
        LocalDateTime date = portfolioManager.getPortfolio().getRunState().getProcessingDateTime();
        LocalDateTime oldestDate = date.minusDays(maxHistoryDays);

        // Get historical data and calculate market value
        fetchHistoricalData(oldestDate, date);

        LinearRegression lr = new LinearRegression();
        HashMap<StockInfo, SimpleRegression> regressions = lr.calculate(portfolio, oldestDate, date);

        return this.createTradingPlan(regressions);
    }

    public Plan createTradingPlan(HashMap<StockInfo, SimpleRegression> regressions) throws Exception {
        plan = new Plan();
        LocalDateTime date = portfolioManager.getPortfolio().getRunState().getProcessingDateTime();
        // LocalDateTime oldestDate = date.minusDays(maxHistoryDays);
        portfolio.updateTotalMarketValue();
        double totalMarketValue = this.portfolio.getTotalMarketValue();

        for (String symbol : levels.keySet()) {
            StockInfo stockInfo = this.portfolio.getStockInfoBySymbol(symbol);
            // Calculate linear regression for symbol
            
            double currentPrice = stockInfo.getPrice();
            if (currentPrice < 0.001) {
                String csv = String.format("%d,%d,%s,%s,%.2f",portfolioManager.getIbWrapper().getClientId(), runId, symbol, date.toString(), currentPrice);
                csv += ",,,,,,,,,,";
                outputStream.write(csv.getBytes(UTF_8));
                throw new Exception("Price is zero! " + currentPrice);
            }
            double position = stockInfo.getPosition();
            SimpleRegression reg = regressions.get(stockInfo);
            double expectedPrice = reg.predict(date.toLocalDate().toEpochDay());
            
            // Find the highest trigger percentage that's below pctDiff
            LevelInfo levelInfo = this.findLevel(symbol, currentPrice, expectedPrice);
            
            double desiredPct = levelInfo.positionPct;
            double marketValue = totalMarketValue * levelInfo.portfolioPct;
            double desiredPosition = (desiredPct * marketValue) / currentPrice;
            double value = position * currentPrice;
            double currentPct = value > 0 ? value / marketValue : 0.0;
            
            // create a csv row
            String altSymbol = levelInfo.altSymbol;
            StockInfo altStockInfo = this.portfolio.getStockInfoBySymbol(altSymbol);
            double altPosition = altStockInfo.getPosition();
            double altPrice = altStockInfo.getPrice();
            double altValue = altPrice * altPosition;

            String csv = String.format("%d,%d,%s,%s",portfolioManager.getIbWrapper().getClientId(), runId, symbol, altSymbol);
            csv += String.format(",%s", PortfolioUtils.dateDashFormatter.format(date));
            csv += String.format(",%.2f,%.2f,%.2f,%.2f,%.2f,%.2f", currentPrice, expectedPrice, altPrice, portfolioManager.getPortfolio().getCashValue(), value, marketValue);
            csv += String.format(",%.2f,%.2f,%f,%f,%f,%.2f", currentPct, desiredPct, desiredPosition, position, altPosition, altValue);

            // Create order if difference exceeds threshold
            log.debug(csv);
            Order order = createOrder(currentPct, desiredPct, desiredPosition, position, currentPrice, stockInfo);
            if (order != null) {
                plan.addOrder(new StockOrder(stockInfo, order));
                csv += String.format(",%s,%s,%d", order.action(), symbol, order.totalQuantity().longValue());
            } else {
                csv += ",none,";
            }

            double altDesiredPosition = (1 - desiredPct) * marketValue / altStockInfo.getPrice();
            Order altOrder = createOrder(1 - currentPct, 1 - desiredPct, altDesiredPosition, altPosition, altStockInfo.getPrice(), altStockInfo);
            if (altOrder != null) {
                plan.addOrder(new StockOrder(altStockInfo, altOrder));
                csv += String.format(",%s,%s,%d", altOrder.action(), altSymbol, altOrder.totalQuantity().longValue());
            } else {
                csv += ",none,";
            }

            csv += "\n";
            // write as csv
            outputStream.write(csv.getBytes(UTF_8));
        }

        return plan;
    }

    public Order createOrder(double currentPct, double desiredPct,
                              double desiredPosition, double position,
                              double currentPrice, StockInfo stockInfo) {
        double value;
        double pctDiff = Math.abs(currentPct - desiredPct);
        if (pctDiff > allowedDiffPct) {
            double quantity = desiredPosition - position;
            value = quantity * currentPrice;

            if (Math.abs(value) > minOrderValue) {
                return OrderUtils.createMarketOrder(stockInfo, value);
            } else {
                log.debug("No order: value = " + value + " minOrderValue = " + minOrderValue);
            }
        } else {
            log.debug("No order: value = " + pctDiff + " allowed " + allowedDiffPct);
        }
        return null;
    }

    public LevelInfo findLevel(String symbol, double currentPrice, double expectedPrice) {
        Map<Double, LevelInfo> symbolLevels = levels.get(symbol);
        double pctDiff = currentPrice / expectedPrice;
        Double foundPct = null;

        for (Map.Entry<Double, LevelInfo> entry : symbolLevels.entrySet()) {
            double triggerPct = entry.getKey();
            if (pctDiff >= triggerPct && (foundPct == null || triggerPct > foundPct)) {
                foundPct = triggerPct;
            }
        }
        if (foundPct != null) {
            LevelInfo levelInfo = symbolLevels.get(foundPct);
            log.debug("{}: found pct: {}, position pct: {}, portfolio pct: {}",
                    symbol, foundPct, levelInfo.positionPct, levelInfo.portfolioPct);
            return levelInfo;
        } else {
            log.debug("{}, price {}, expected {}: no pct found", symbol, currentPrice, expectedPrice);
        }
        return null;
    }

    public void fetchHistoricalData(LocalDateTime startDate, LocalDateTime endDate)
            throws NoPriceException, RunnableException, IOException, URISyntaxException {
        // get the number of days
        long days = DAYS.between(startDate, endDate);
        this.hm.fetchHistory(startDate, days);
    }

    @Override
    public void clearFiles() {
        try {
            FileUtils.deleteQuietly(new File(getBaseDir()));
        } catch (Exception e) {
            log.error("Error deleting run directory: " + e.getMessage());
        }
    }
    public static double getRandom(double min, double max) {
        return min + Math.random() * (max - min);
    }
}
