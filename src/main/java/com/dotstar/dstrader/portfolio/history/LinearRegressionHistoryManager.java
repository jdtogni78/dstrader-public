package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import lombok.Getter;
import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.apache.logging.log4j.Level;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HashMap;

public class LinearRegressionHistoryManager extends SimulatedHistoryManager {
    @Getter
    HashMap<StockInfo, SimpleRegression> regressions = new HashMap<>();

    public LinearRegressionHistoryManager(PortfolioManager portfolioManager) {
        super(portfolioManager);
        suppressNoPrices = true;
    }

    protected void startSimulation() {
        portfolioManager.startSimulation(priceCache, ibWrapper.getOrderStatusController());
        regressions.clear();
    }

    @Override
    protected void simulateDay(Portfolio portfolio, LocalDateTime lastDay, LocalDateTime today) throws Exception {
        portfolio.getStocks().forEach(stock -> {
            SimpleRegression simpleRegression = regressions.computeIfAbsent(stock, k -> new SimpleRegression());
            simpleRegression.addData(today.toLocalDate().toEpochDay(), stock.getPrice());
        });
    }

    protected void presetDay(LocalDateTime today, Portfolio portfolio) {}


}