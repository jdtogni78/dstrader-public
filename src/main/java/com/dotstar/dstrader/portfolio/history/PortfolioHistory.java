package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import javax.swing.*;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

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

    public void writeToOut(String fileName) throws Exception {
        String content = jsonString();
        PortfolioUtils.writeToOut(fileName, content, true);
    }
}
