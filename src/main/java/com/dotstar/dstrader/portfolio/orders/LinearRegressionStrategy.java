package com.dotstar.dstrader.portfolio.orders;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import static java.nio.charset.StandardCharsets.UTF_8;
import java.time.LocalDate;
import java.time.LocalDateTime;
import static java.time.temporal.ChronoUnit.DAYS;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.json.JSONArray;
import org.json.JSONObject;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.LinearRegression;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.history.HistoryManager;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.history.RebalanceHistoryManager;
import com.dotstar.dstrader.portfolio.model.Plan;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Order;
import com.ib.client.Types;

import lombok.AllArgsConstructor;
import lombok.Getter;

public class LinearRegressionStrategy extends BaseStrategy {
    static Logger log = LogManager.getLogger("LinearRegressionStrategy");
    static String dirPrefix = "out/runa_";
    public static final String NAME = "LinearRegression";

    private final int maxHistoryDays;
    private final double minOrderValue;
    @Getter
    private final Map<String, Map<Double, LevelInfo>> levels;
    private final Map<String, Order> orders;
    private final double allowedDiffPct;
    private final PortfolioManager portfolioManager;
    private HistoryManager hm;
    private File outputFile;
    private FileOutputStream outputStream;
    private int runId;

    @AllArgsConstructor
    public static class LevelInfo {
        public double triggerPct;
        public double positionPct;
        public double portfolioPct;
        public String altSymbol;
    }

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
        this.levels = new HashMap<>();
        this.orders = new HashMap<>();
        this.allowedDiffPct = 0.02;

        try {
            // create the out directory if it doesn't exist
            File outDir = new File("out");
            if (!outDir.exists()) {
                outDir.mkdirs();
            }

            this.outputFile = new File(dirPrefix + ibWrapper.getClientId() + "/run_details_" + ibWrapper.getClientId() + "_" + runId + ".csv");
            if (!outputFile.exists()) {
                outputFile.getParentFile().mkdirs();
            }
            this.outputStream = new FileOutputStream(outputFile);
            String header = "client_id,run_id,symbol,alt_symbol,date,price,expected_price,cash,value,market_value,pct,desired_pct,desired_position,position,alt_position,order_action,order_symbol,order_quantity\n";
            try {
                outputStream.write(header.getBytes(UTF_8));
            } catch (IOException ex) {
                log.error("Error writing header to output file", ex);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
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

            String csv = String.format("%d,%d,%s,%s",portfolioManager.getIbWrapper().getClientId(), runId, symbol, altSymbol);
            csv += String.format(",%s", PortfolioUtils.dateDashFormatter.format(date));
            csv += String.format(",%.2f,%.2f,%.2f,%.2f,%.2f", currentPrice, expectedPrice, portfolioManager.getPortfolio().getCashValue(), value, marketValue);
            csv += String.format(",%.2f,%.2f,%f,%f,%f", currentPct, desiredPct, desiredPosition, position, altPosition);

//            double altPrice = altStockInfo.getPrice();
//            double altValue = altPrice * altPosition;
//            csv += String.format(",%.2f,%.2f,%.2f,%.2f,%.2f,%.2f", currentPrice, expectedPrice, altPrice, portfolioManager.getPortfolio().getCashValue(), value, marketValue);
//            csv += String.format(",%.2f,%.2f,%f,%f,%f,%.2f", currentPct, desiredPct, desiredPosition, position, altPosition, altValue);

            // Create order if difference exceeds threshold
            log.debug(csv);
            Order order = createOrder(currentPct, desiredPct, desiredPosition, position, currentPrice, stockInfo);
            if (order != null) {
                plan.add(new StockOrder(stockInfo, order));
                csv += String.format(",%s,%s,%d", order.action(), symbol, order.totalQuantity().longValue());
            } else {
                csv += ",none,";
            }

            double altDesiredPosition = (1 - desiredPct) * marketValue / altStockInfo.getPrice();
            Order altOrder = createOrder(1 - currentPct, 1 - desiredPct, altDesiredPosition, altPosition, altStockInfo.getPrice(), altStockInfo);
            if (altOrder != null) {
                plan.add(new StockOrder(altStockInfo, altOrder));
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

    public static void main(String[] args) throws Exception {
        // String run = "{\"id\": 12, \"symbol\": \"SOXL\", \"prices\": [0, 1.1006381629898325, 1.3696959583996557, 1], \"pos\": [1, 0.491602997432385, 0.359338493253737], " +
                    // "\"min_order\": 668.3652978266932, \"history_days\": 1460, \"sim_id\": 3125, \"startDate\": \"2016-01-01\", \"endDate\": \"2024-10-01\"}";
        // String run = "{\"id\": 0, \"symbol\": \"SOXL\", \"prices\": [0, 0.2164530550237561, 0.7720439391288518, 1], \"pos\": [1, 0.23094576583056015, 0.019080672476038396], " +
        //             "\"min_order\": 208.8115025407184, \"history_days\": 1095, \"sim_id\": 3125, \"startDate\": \"2016-01-01\", \"endDate\": \"2018-01-01\"}";

        // // parse as json
        // JSONObject json = new JSONObject(run);
        // int sim_id = json.getInt("sim_id");
        // int id = json.getInt("id");
        // String symbol = json.getString("symbol");
        // JSONArray prices = json.getJSONArray("prices");
        // JSONArray positions = json.getJSONArray("pos");
        // double min_order = json.getDouble("min_order");
        // int history_days = json.getInt("history_days");


        int clientId = new Random().nextInt(10000);
        List<JSONObject> runs = createRuns(1000, clientId);
        
        // int srcClientId = 8797;
        // List<JSONObject> runs = loadRuns(srcClientId);
        // filter first 5
//        runs = runs.subList(0, 5);

        // write the runs to a file
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.setClientId(clientId);
        // ibWrapper.port = IBWrapper.tws_live_port;
        // ibWrapper.connect();

        String file = dirPrefix + clientId + "/results_" + clientId + ".csv";
        if (!new File(file).exists()) {
            new File(file).getParentFile().mkdirs();
        }
        try (FileOutputStream resultFile = new FileOutputStream(file)) {
            String csvH = "client_id,run_id,symbol,alt_symbol,prices,pos,min_order,history_days,startDate,endDate,mkt_value,appreciation\n";
            resultFile.write(csvH.getBytes(UTF_8));
            for (JSONObject run : runs) {
                String symbol = run.getString("symbol");
                String alt_symbol = run.getString("alt_symbol");
                LocalDateTime startDate = LocalDate.parse(run.getString("startDate"), PortfolioUtils.dateDashFormatter).atTime(10,0);
                LocalDateTime endDate = LocalDate.parse(run.getString("endDate"), PortfolioUtils.dateDashFormatter).atTime(10,0);
                
                PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
                Portfolio port = portfolioManager.getPortfolio();
                port.reset();
                port.setTag("sim_" + ibWrapper.getClientId() + "_" + run.getInt("id"));
                double initial_cash = 10000.0;
                port.setCashValue(initial_cash);
                StockInfo stockInfo = StockInfo.builder()
                        .symbol(symbol)
                        .type(Types.SecType.STK)
                        .build();
                port.add(stockInfo);
                StockInfo altStockInfo = StockInfo.builder()
                        .symbol(alt_symbol)
                        .type(Types.SecType.STK)
                        .build();
                port.add(altStockInfo);
                
                Portfolio portfolio = portfolioManager.getPortfolio();
                portfolio.setMinimumOrder(run.getDouble("min_order"));
                portfolio.setLookbackDays(run.getInt("history_days"));
                LinearRegressionStrategy lr = new LinearRegressionStrategy(portfolioManager, run.getInt("id"));
                lr.fetchHistoricalData(startDate.minusDays(run.getInt("history_days")), endDate);
                JSONArray pos1 = run.getJSONArray("pos");
                JSONArray prices = run.getJSONArray("prices");
                for (int i = 0; i < pos1.length(); i++) {
                    double pos = pos1.getDouble(i);
                    double pct = prices.getDouble(i);
                    lr.addLevel(symbol, pct, pos, 0.98, alt_symbol);
                }
                
                portfolio.getRunState().setRebalancePeriod(30);
                portfolioManager.setStrategy(lr);
                RebalanceHistoryManager historyManager = new RebalanceHistoryManager(portfolioManager);
                historyManager.simulate(startDate, endDate);
                
                PriceCache.mainCache().close();
                
                double mktValue = portfolio.getTotalMarketValue();

                
                String csv2 = String.format("%d,%d,%s,%s,%s,%s",
                        ibWrapper.getClientId(), run.getInt("id"), symbol, alt_symbol, prices.toString(), pos1.toString());
                csv2 += String.format(",%f,%d,%s,%s,%f",
                        run.getDouble("min_order"), run.getInt("history_days"), run.getString("startDate"), run.getString("endDate"), mktValue);
                double appreciation = mktValue / initial_cash;
                csv2 += String.format(",%f", appreciation);
                
                // print to a file
                resultFile.write((csv2 + "\n").getBytes(UTF_8));
                resultFile.flush();
            }
        }
    }

    private static List<JSONObject> loadRun(int clientId, int runId) throws FileNotFoundException, IOException {
        List<JSONObject> runs = loadRuns(clientId);
        return runs.stream().filter(run -> run.getInt("id") == runId).collect(Collectors.toList());
    }

    private static List<JSONObject> loadRuns(int clientId) throws FileNotFoundException, IOException {
        File runsFile = new File(dirPrefix + clientId + "/runs_" + clientId + ".json");
        List<JSONObject> runs = new ArrayList<>();
        try (FileInputStream runsStream = new FileInputStream(runsFile)) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(runsStream));
            String line;
            while ((line = reader.readLine()) != null) {
                runs.add(new JSONObject(line));
            }
        }
        return runs;
    }

    private static @NotNull List<JSONObject> createRuns(int num_runs, int clientId) throws IOException {
        List<JSONObject> runs = new ArrayList<>();
        for (int i = 0; i < num_runs; i++) {
            double min_order = 500.0;
            double p1 = Math.random() * 1.5; // allow for 50% increase
            double p2 = Math.random() * 1.5;
            double p3 = Math.random() * 1.5;
            double[] sorted_p = {p1, p2, p3};
            Arrays.sort(sorted_p);
            double[] price_ranges = {0, sorted_p[0], sorted_p[1], sorted_p[2]};
            double c1 = Math.random();
            double c2 = Math.random();
            double c3 = Math.random();
            double[] sorted_c = {c1, c2, c3};
            Arrays.sort(sorted_c);
            double[] pos_ranges = {1, sorted_c[2], sorted_c[1], sorted_c[0]};
            int history_days = 4 * 365;

            // lets try some restrictions
            // p3 > 1.4, c2 > 0.7, c3 < 0.3 - run_9444
            // if (sorted_p[2] < 1.4 || sorted_c[1] < 0.7 || sorted_c[0] > 0.3) {
            // NEW: 1.42 < p3 < 1.46, c2 > 0.8, c3 < 0.1 - new run based on run_9444
//                i--;
//                continue;
//            }

            runs.add(new JSONObject()
                .put("id", i)
                .put("symbol", "SOXL")
                .put("startDate", "2016-01-01")
                .put("endDate", "2024-11-01")
                .put("prices", new JSONArray(price_ranges))
                .put("pos", new JSONArray(pos_ranges))
                .put("min_order", min_order)
                .put("history_days", history_days)
                .put("alt_symbol", "SPXL"));
        }

        File runsFile = new File(dirPrefix + clientId + "/runs_" + clientId + ".json");
        if (!runsFile.exists()) {
            runsFile.getParentFile().mkdirs();
        }
        try (FileOutputStream runsStream = new FileOutputStream(runsFile)) {
            for (JSONObject run : runs) {
                runsStream.write((run.toString() + "\n").getBytes(UTF_8));
            }
        }

        return runs;
    }
}
