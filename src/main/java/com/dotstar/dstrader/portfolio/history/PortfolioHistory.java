package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import javax.swing.*;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

public class PortfolioHistory {
    private final Map<LocalDate, Portfolio> history = new TreeMap<>();

    public void put(LocalDate date, Portfolio portfolio) {
        try {
            history.put(date, (Portfolio) portfolio.clone());
        } catch (CloneNotSupportedException e) {
            e.printStackTrace();
        }
    }

    public void clear() {
        history.clear();
    }

    public void createChart() {
        SwingUtilities.invokeLater(() -> {
            try {
                PortfolioHistoryChart example = new PortfolioHistoryChart(this);
                example.setAlwaysOnTop(true);
                example.pack();
                example.setSize(1900, 1000);
                example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                example.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public Map<LocalDate, Portfolio> getData() {
        return history;
    }

    public String jsonString() {
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        return gson.toJson(history);
    }

    public void exportAsJSONToOut(String fileName) throws Exception {
        System.out.println("exportAsJSONToOut(" + fileName + ")");
        String content = jsonString();
        PortfolioUtils.writeToOut(fileName, content, true);
    }

    public void exportAsCSVToOut(String fileName) throws Exception {
        System.out.println("exportAsCSVToOut(" + fileName + ")");
        Portfolio portfolioConfig = history.entrySet().iterator().next().getValue();
        List<StockInfo> stocksConfig = portfolioConfig.getStocks();
        Stream<String> pricesHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " price");
        Stream<String> positionsHeader = stocksConfig.stream().map(stockInfo -> stockInfo.getSymbol() + " position");
        Stream<String> dateHeader = Stream.of("date");
        Stream<String> headers = Stream.concat(Stream.concat(dateHeader, pricesHeader), positionsHeader);
        try (
                BufferedWriter writer = Files.newBufferedWriter(PortfolioUtils.outPath(fileName));
                CSVPrinter csvPrinter = new CSVPrinter(writer, CSVFormat.DEFAULT
                        .withHeader(headers.toArray(String[]::new)));
        ) {
            for (Map.Entry<LocalDate, Portfolio> entry : history.entrySet()) {
                LocalDate date = entry.getKey();
                Portfolio portfolio = entry.getValue();

                List<StockInfo> stocks = portfolio.getStocks();
                Stream<Double> prices = stocks.stream().map(StockInfo::getPrice);
                Stream<Double> positions = stocks.stream().map(StockInfo::getPosition);
                Stream<String> dateString = Stream.of(date.format(PortfolioUtils.dateDashFormatter));
                Stream<Object> data = Stream.concat(Stream.concat(dateString, prices), positions);

                csvPrinter.printRecord(data.toArray());
            }
            csvPrinter.flush();
        }
    }
}
