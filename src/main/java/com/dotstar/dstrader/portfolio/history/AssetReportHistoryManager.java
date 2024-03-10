package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import org.apache.logging.log4j.Level;

import java.time.LocalDateTime;

public class AssetReportHistoryManager extends SimulatedHistoryManager {
    private final String fundCode;
    private final String mode;

    public AssetReportHistoryManager(PortfolioManager portfolioManager, String fundCode, String mode) {
        super(portfolioManager);
        this.fundCode = fundCode;
        this.mode = mode;
        suppressNoPrices = true;
    }

    protected void startSimulation() {
        portfolioManager.startSimulation(priceCache, ibWrapper.getOrderStatusController());
    }

    protected void presetDay(LocalDateTime today, Portfolio portfolio) {}

    protected void simulateDay(Portfolio portfolio, LocalDateTime lastDay, LocalDateTime today)
            throws Exception {
        portfolio.printBasics(Level.DEBUG);
        portfolio.sendAssetReport(fundCode, mode);
    }
}