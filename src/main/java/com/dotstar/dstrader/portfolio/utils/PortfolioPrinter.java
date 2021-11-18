package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.BufferedWriter;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Stream;

public class PortfolioPrinter {
    private CSVPrinter csvPrinter;
    private Stream<String> headers;
    private Stream<Object> data;

    public void createCsv(String fileName) throws IOException, URISyntaxException {
        BufferedWriter writer = Files.newBufferedWriter(PortfolioUtils.outPath(fileName));
        csvPrinter = new CSVPrinter(writer, CSVFormat.DEFAULT
                .withHeader(getHeaders().toArray(String[]::new)).withRecordSeparator('\n'));
    }

    public Stream<Object> createRow(Portfolio portfolio) throws IOException {
        List<StockInfo> stocks = portfolio.getStocks();

        Stream<String> dateString = Stream.of(portfolio.getRunState().getProcessingDateTimeString());
        Stream<String> tag = Stream.of(portfolio.getTag());
        Stream<String> totalMarketValue = Stream.of(
                PortfolioUtils.currencyFormat.format(portfolio.getTotalMarketValue()));
        Stream<String> cashValue = Stream.of(
                PortfolioUtils.currencyFormat.format(portfolio.getCashValue()));

        data = Stream.concat(dateString, tag);
        data = Stream.concat(data, totalMarketValue);
        data = Stream.concat(data, cashValue);

        if (stocks.size() > 0) {
            Stream<String> prices = stocks.stream().map(stockInfo ->
                    PortfolioUtils.currencyFormat.format(stockInfo.getPrice()));
            Stream<Double> positions = stocks.stream().map(StockInfo::getPosition);
            Stream<String> marketValue = stocks.stream().map(stockInfo ->
                    PortfolioUtils.currencyFormat.format(stockInfo.getMarketValue()));
            Stream<String> minShare = stocks.stream().map(stockInfo1 ->
                    PortfolioUtils.percentFormat.format(stockInfo1.getTargetShare() - stockInfo1.getDeviationTrigger()));
            Stream<String> maxShare = stocks.stream().map(stockInfo1 ->
                    PortfolioUtils.percentFormat.format(stockInfo1.getTargetShare() + stockInfo1.getDeviationTrigger()));
            Stream<String> currentShares = stocks.stream().map(stockInfo -> {
                try {
                    return PortfolioUtils.percentFormat.format(stockInfo.getCurrentShare());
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

        return data;
    }

    public Stream<String> createHeaders(Portfolio portfolio) {
        headers = Stream.of("date", "tag", "total market value", "cash value");

        if (portfolio != null) {
            List<StockInfo> stocksConfig = portfolio.getStocks();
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

        return headers;
    }

    public Stream<String> getHeaders() {
        return headers;
    }

    public void setHeaders(Stream<String> headers) {
        this.headers = headers;
    }

    public void flush() throws IOException {
        csvPrinter.flush();
    }
}
