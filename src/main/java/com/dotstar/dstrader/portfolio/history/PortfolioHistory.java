package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioPrinter;

import javax.swing.*;
import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;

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

        PortfolioPrinter printer = new PortfolioPrinter();

        Iterator<Map.Entry<LocalDate, List<Portfolio>>> iterator = history.entrySet().iterator();
        if (iterator.hasNext()) {
            Portfolio portfolio = iterator.next().getValue().iterator().next();
            printer.createHeaders(portfolio);
        } else {
            printer.createHeaders(null);
        }

        printer.createCsv(fileName);

        for (Map.Entry<LocalDate, List<Portfolio>> list : history.entrySet()) {
            LocalDate date = list.getKey();
            for (Portfolio portfolio : list.getValue()) {
                printer.createRow(portfolio);
            }
        }
        printer.flush();
    }
}
