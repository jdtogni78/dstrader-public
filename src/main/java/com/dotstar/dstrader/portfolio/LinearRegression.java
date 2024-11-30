package com.dotstar.dstrader.portfolio;

import java.awt.Dimension;
import java.io.FileWriter;
import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import static java.time.temporal.ChronoUnit.DAYS;
import java.util.Date;
import java.util.HashMap;

import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.apache.logging.log4j.util.TriConsumer;
import org.jfree.data.time.Day;
import org.jfree.data.time.TimeSeriesCollection;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.history.DSChart;
import com.dotstar.dstrader.portfolio.history.LinearRegressionHistoryManager;
import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.ChartUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Types;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class LinearRegression {

    public static void main(String[] args) throws ParseException {

        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");
        Date date1 = dateFormat.parse("2022-01-01");
        Date date2 = dateFormat.parse("2022-01-02");

        SimpleRegression simpleRegression = new SimpleRegression();
        simpleRegression.addData(date1.getTime(), 1);
        simpleRegression.addData(date2.getTime(), 2);

        // Extract slope and intercept from the parameters
        double slope = simpleRegression.getSlope();
        double intercept = simpleRegression.getIntercept();

        // Print the results
        System.out.println("Slope: " + slope);
        System.out.println("Intercept: " + intercept);

        calculateOptionPrice(6.5, 26.9, 10, 110.0); // 136.90
        calculateOptionPrice(6.5, 17.5, 10, 125.0); // 142.50, 17500
    }

    // create a function that calculates option price
    public static double futurePrice(double slope, double intercept, double time) {
        return slope * time + intercept;
    }

    public static double calculateOptionPrice(double fee, double contractPrice, double contractQty, double strikePrice) {
        Date date = new Date();
        double contractCost = contractPrice * contractQty * 100.0;
        // double totalCost = contractCost + fee;
        double totalShares = contractQty * 100.0;
        double breakEven = strikePrice + contractCost / totalShares;

        System.out.println("Total Cost: " + contractCost);
        System.out.println("Break Even: " + breakEven);

        double expectedPrice = futurePrice(0.5, 0.5, date.getTime());
        double expectedProfit = (expectedPrice - strikePrice) * totalShares - contractCost;
        System.out.println("Expected Price: " + expectedPrice);
        System.out.println("Expected Profit: " + expectedProfit);

        return expectedPrice;
    }

    public LinearRegressionHistoryManager linearRegression(PortfolioManager portfolioManager, LocalDateTime startDate, LocalDateTime endDate) throws Exception {
        LinearRegressionHistoryManager hm = new LinearRegressionHistoryManager(portfolioManager);
        portfolioManager.setHistoryManager(hm);
        hm.simulate(startDate, endDate, true);
        hm.getRegressions().forEach((stock, regression) -> {
            double intercept = regression.getIntercept();
            log.debug("symbol: {}, startDate: {}, endDate: {}, slope: {}, intercept: {}", stock.getSymbol(),
                    PortfolioUtils.dateDashFormatter.format(startDate), PortfolioUtils.dateDashFormatter.format(endDate),
                    regression.getSlope(), intercept);
        });
        return hm;
    }

    public void createChart(Portfolio portfolio, String symbol, Types.SecType type, LocalDateTime startDate, LocalDateTime endDate) throws Exception {
        IBWrapper ibWrapper = new IBWrapper();
//        ibWrapper.port = IBWrapper.tws_live_port;
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolio.getStocks().stream().findFirst().get().setPosition(1);
        portfolioManager.setPortfolio(portfolio);

        LinearRegressionHistoryManager hm = linearRegression(portfolioManager, startDate, endDate);

//        hm.getChanges().createChart("before");

        try {
            DSChart chart = new DSChart("Portfolio History Chart");
            PortfolioHistory changes = hm.getHistory();
            TriConsumer<TimeSeriesCollection, Day, Portfolio> portMV = (TimeSeriesCollection ds, Day day, Portfolio portfolio1) -> {
                chart.findSeries(ds, portfolio.getName()).add(day, portfolio1.getTotalMarketValue());
            };

            hm.getRegressions().forEach((stock, regression) -> {
                TimeSeriesCollection marketDS = new TimeSeriesCollection();
                String title = "Regression " + stock.getSymbol();
                chart.createStockDataset(changes, "before", marketDS, portMV, null);
                marketDS.addSeries(chart.createRegressionSeries(title,regression.getSlope(), regression.getIntercept(),
                        startDate.toLocalDate(), endDate.toLocalDate()));

                Dimension size = new Dimension(3000, 1500);
                chart.createTSChart(title + " - Value", "Date", "$", size, marketDS);
            });
            ChartUtils.saveImage(symbol, "before", chart);
        } catch (Exception e) {
            e.printStackTrace();
        }

        ibWrapper.disconnect();
        PriceCache.mainCache().close();
    }

    public HashMap<StockInfo, SimpleRegression> calculate(Portfolio portfolio, LocalDateTime startDate, LocalDateTime endDate) throws IOException {
        HashMap<StockInfo, SimpleRegression> regressions = new HashMap<>();
        PriceCache priceCache = PriceCache.mainCache();
        try (FileWriter fileWriter = new FileWriter("out/regression.csv", false)) {
            portfolio.getStocks().forEach(stock -> {
                SimpleRegression simpleRegression = regressions.computeIfAbsent(stock, k -> new SimpleRegression());
                String symbol = stock.getSymbol();
                int days = (int) DAYS.between(startDate.toLocalDate(), endDate);
                for (int day = 0; day < days; day++) {
                    LocalDateTime today = startDate.plusDays(day);
                    if (today.getDayOfWeek() == DayOfWeek.SATURDAY || today.getDayOfWeek() == DayOfWeek.SUNDAY) {
                        continue;
                    }
                    long epochDay = today.toLocalDate().toEpochDay();
                    Double price = priceCache.get(today, symbol);
                    if (price != null && price != 0) {
                        // log.debug("{}: {} -> {}", today, epochDay, price);
                        // try {
                        //     // write to file
                        //     fileWriter.write(String.format("%s,%s,%s\n", today, epochDay, price));
                        // } catch (IOException ex) {
                        // }
                        simpleRegression.addData(epochDay, price);
//                } else {
//                    log.warn("skip " + today);
                    }
                }
                double slope = simpleRegression.getSlope();
                double intercept = simpleRegression.getIntercept();
                log.debug("symbol: {}, startDate: {}, endDate: {}, slope: {}, intercept: {}, prediction: {}", stock.getSymbol(),
                        PortfolioUtils.dateDashFormatter.format(startDate), PortfolioUtils.dateDashFormatter.format(endDate),
                        slope, intercept,
                        simpleRegression.predict(LocalDate.of(2024,1,1).toEpochDay()));
            });
        }
        return regressions;
    }
}
