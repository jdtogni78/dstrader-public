package com.dotstar.dstrader.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.history.RebalanceHistoryManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Types;
import org.jetbrains.annotations.NotNull;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static com.dotstar.dstrader.portfolio.orders.LinearRegressionStrategy.dirPrefix;
import static com.dotstar.dstrader.portfolio.orders.LinearRegressionStrategy.getRandom;
import static java.nio.charset.StandardCharsets.UTF_8;

public class LinearRegressionRunner {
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

        PriceCache.mainCache().setQuiet(true);
        // int srcClientId = 8797;
        // List<JSONObject> runs = loadRuns(srcClientId);
        // filter first 5
//        runs = runs.subList(0, 5);

        executeRuns(clientId, runs);
    }

    private static void executeRuns(int clientId, List<JSONObject> runs) throws Exception {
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
                port.addStock(stockInfo);
                StockInfo altStockInfo = StockInfo.builder()
                        .symbol(alt_symbol)
                        .type(Types.SecType.STK)
                        .build();
                port.addStock(altStockInfo);

                Portfolio portfolio = portfolioManager.getPortfolio();
                portfolio.setMinimumOrder(run.getDouble("min_order"));
                portfolio.setLookbackDays(run.getInt("history_days"));
                JSONArray pos1 = run.getJSONArray("pos");
                JSONArray prices = run.getJSONArray("prices");
                LinearRegressionStrategy lr = new LinearRegressionStrategy(portfolioManager, run.getInt("id"));
                lr.fetchHistoricalData(startDate.minusDays(run.getInt("history_days")), endDate);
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
            /*
             lets try some restrictions
             Run 9444 - noalt, p3 > 1.4, c2 > 0.7, c3 < 0.3 - run_9444
             Run XXXX - noalt, 1.42 < p3 < 1.46, c2 > 0.8, c3 < 0.1 - new run based on run_9444
             Run 7928 - IAU
             Run 5050 - SPXL
             Run  771 - SPXL, p2 > 1.2, p3 > 1.35, c1 > 0.7, c2 > 0.2, c3 < 0.2, max 1.5
             Run 9072 - SPXL, p2 > 1.4, p3 > 1.4,  c1 > 0.85, c2 > 0.6, c3 < 0.1, max 3
             Run 3541 - IVV, max 3
            */
            double min_p3 = 0, min_p2 = 0, min_p1 = 0, min_c3 = 0, min_c2 = 0, min_c1 = 0, max_p = 3.0;
//            double min_p3 = 1.4,  min_p2 = 1.4, min_p1 = 0, min_c3 = 0.85, min_c2 = 0.6, min_c1 = 0.1, max_p = 3.0;
            String symbol = "SOXL";
            String alt_symbol = "IVV";

            double p1 = getRandom(min_p1, max_p); // allow for 50% increase
            double p2 = getRandom(min_p2, max_p);
            double p3 = getRandom(min_p3, max_p);
            double[] sorted_p = {p1, p2, p3};
            Arrays.sort(sorted_p);
            double[] price_ranges = {0, sorted_p[0], sorted_p[1], sorted_p[2]};
            double c1 = getRandom(min_c1, 1.0);
            double c2 = getRandom(min_c2, 1.0);
            double c3 = getRandom(min_c3, 1.0);
            double[] sorted_c = {c1, c2, c3};
            Arrays.sort(sorted_c);
            double[] pos_ranges = {1, sorted_c[2], sorted_c[1], sorted_c[0]};
            int history_days = 4 * 365;

            // skip if reverse conditions
            if (sorted_p[2] < min_p3 || sorted_p[1] < min_p2 || sorted_p[0] < min_p1
                    || sorted_c[2] < min_c3 || sorted_c[1] < min_c2 || sorted_c[0] < min_c1) {
                i--;
                continue;
            }

            runs.add(new JSONObject()
                    .put("id", i)
                    .put("symbol", symbol)
                    .put("startDate", "2016-01-01")
                    .put("endDate", "2024-11-01")
                    .put("prices", new JSONArray(price_ranges))
                    .put("pos", new JSONArray(pos_ranges))
                    .put("min_order", min_order)
                    .put("history_days", history_days)
                    .put("alt_symbol", alt_symbol));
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
