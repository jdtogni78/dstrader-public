package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.Portfolio;

import javax.swing.*;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

public class PortfolioHistory {
    private final Map<LocalDate, Portfolio> history = new HashMap<>();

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
            PortfolioHistoryChart example = new PortfolioHistoryChart(this);
            example.setAlwaysOnTop(true);
            example.pack();
            example.setSize(600, 400);
            example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            example.setVisible(true);
        });
    }

    public Map<LocalDate, Portfolio> getData() {
        return history;
    }
}
