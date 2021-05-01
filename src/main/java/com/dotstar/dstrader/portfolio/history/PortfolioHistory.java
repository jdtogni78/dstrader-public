package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.StockInfo;

import javax.swing.*;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

public class PortfolioHistory {
    private final Map<LocalDate, List<Portfolio>> history = new TreeMap<>();

    public void put(LocalDate date, Portfolio portfolio, String tag) {
        try {
            List<Portfolio> list = history.get(date);
            if (!history.containsKey(date)) {
                list = new ArrayList<>();
                history.put(date, list);
            }
            Portfolio clone = (Portfolio) portfolio.clone();
            clone.setTag(tag);
            list.add(clone);
        } catch (CloneNotSupportedException e) {
            e.printStackTrace();
        }
    }

    public void clear() {
        history.clear();
    }

    public void createChart(String tag) {
        SwingUtilities.invokeLater(() -> {
            try {
                PortfolioHistoryChart example = new PortfolioHistoryChart(this, tag);
                example.pack();
                example.setSize(1900, 1000);
                example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                example.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public Map<LocalDate, List<Portfolio>> getData() {
        return history;
    }

    public void exportAsCSVToOut(String fileName) throws IOException, URISyntaxException {
        System.out.println("exportAsCSVToOut(" + fileName + ")");

        Stream<String> headers = Stream.of("date", "tag", "total market value", "cash value");

        Iterator<Map.Entry<LocalDate, List<Portfolio>>> iterator = history.entrySet().iterator();
        if (iterator.hasNext()) {
            Portfolio portfolioConfig = iterator.next().getValue().iterator().next();
            List<StockInfo> stocksConfig = portfolioConfig.getStocks();
            Stream<String> pricesHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " price");
            Stream<String> positionsHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " position");
            Stream<String> marketValueHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " market value");
            Stream<String> currentShareHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " current share");
            Stream<String> minShareHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " min share");
            Stream<String> maxShareHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " max share");
            Stream<String> needsRebalanceHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " needs rebalance");

            headers = Stream.concat(headers, pricesHeader);
            headers = Stream.concat(headers, positionsHeader);
            headers = Stream.concat(headers, marketValueHeader);
            headers = Stream.concat(headers, currentShareHeader);
            headers = Stream.concat(headers, minShareHeader);
            headers = Stream.concat(headers, maxShareHeader);
            headers = Stream.concat(headers, needsRebalanceHeader);
        }


        try (
                BufferedWriter writer = Files.newBufferedWriter(PortfolioUtils.outPath(fileName));
                CSVPrinter csvPrinter = new CSVPrinter(writer, CSVFormat.DEFAULT
                        .withHeader(headers.toArray(String[]::new)))
        ) {
            for (Map.Entry<LocalDate, List<Portfolio>> list : history.entrySet()) {
                LocalDate date = list.getKey();
                for (Portfolio portfolio : list.getValue()) {
                    List<StockInfo> stocks = portfolio.getStocks();

                    Stream<String> dateString = Stream.of(date.format(PortfolioUtils.dateDashFormatter));
                    Stream<String> tag = Stream.of(portfolio.getTag());
                    Stream<Double> totalMarketValue = Stream.of(portfolio.getTotalMarketValue());
                    Stream<Double> cashValue = Stream.of(portfolio.getCashValue());

                    Stream<Object> data = Stream.concat(dateString, tag);
                    data = Stream.concat(data, totalMarketValue);
                    data = Stream.concat(data, cashValue);

                    if (stocks.size() > 0) {
                        Stream<Double> prices = stocks.stream().map(StockInfo::getPrice);
                        Stream<Double> positions = stocks.stream().map(StockInfo::getPosition);
                        Stream<Double> marketValue = stocks.stream().map(StockInfo::getMarketValue);
                        Stream<Double> minShare = stocks.stream().map(stockInfo1 -> stockInfo1.getTargetShare() - stockInfo1.getDeviationTrigger());
                        Stream<Double> maxShare = stocks.stream().map(stockInfo1 -> stockInfo1.getTargetShare() + stockInfo1.getDeviationTrigger());
                        Stream<Double> currentShares = stocks.stream().map(stockInfo -> {
                            try {
                                return stockInfo.getCurrentShare();
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                            return null;
                        });
                        Stream<Boolean> needsRebalance = stocks.stream().map(StockInfo::needsRebalance);

                        data = Stream.concat(data, prices);
                        data = Stream.concat(data, positions);
                        data = Stream.concat(data, marketValue);
                        data = Stream.concat(data, currentShares);
                        data = Stream.concat(data, minShare);
                        data = Stream.concat(data, maxShare);
                        data = Stream.concat(data, needsRebalance);
                    }

                    csvPrinter.printRecord(data.toArray());
                }
            }
            csvPrinter.flush();
        }
    }
}
