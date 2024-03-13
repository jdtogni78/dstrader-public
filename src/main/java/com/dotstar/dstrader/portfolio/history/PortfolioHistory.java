package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.utils.PortfolioPrinter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.swing.*;
import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

public class PortfolioHistory {
    static Logger log = LogManager.getLogger("PortfolioHistory");
    private final Map<LocalDateTime, List<Portfolio>> history = new TreeMap<>();

    public void put(LocalDateTime date, Portfolio portfolio, String tag) {
        try {
            List<Portfolio> list = history.get(date);
            if (!history.containsKey(date)) {
                list = new ArrayList<>();
                history.put(date, list);
            }
            Portfolio clone = (Portfolio) portfolio.clone();
            clone.addTag(tag);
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
                DSChart example = new DSChart("Portfolio History Chart");
                example.historyChart(this, tag);
                example.pack();
                example.setSize(1900, 1000);
                example.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                example.setVisible(true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public Map<LocalDateTime, List<Portfolio>> getData() {
        return history;
    }

    public void exportAsCSVToOut(String fileName) throws IOException, URISyntaxException {
        log.debug("exportAsCSVToOut(" + fileName + ")");

        PortfolioPrinter printer = new PortfolioPrinter();

        Iterator<Map.Entry<LocalDateTime, List<Portfolio>>> iterator = history.entrySet().iterator();
        if (iterator.hasNext()) {
            Portfolio portfolio = iterator.next().getValue().iterator().next();
            printer.createHeaders(portfolio);
        } else {
            printer.createHeaders(null);
        }

        printer.createCsv(fileName);

        for (Map.Entry<LocalDateTime, List<Portfolio>> list : history.entrySet()) {
            for (Portfolio portfolio : list.getValue()) {
                printer.createRow(portfolio);
            }
        }
        printer.flush();
    }
}
