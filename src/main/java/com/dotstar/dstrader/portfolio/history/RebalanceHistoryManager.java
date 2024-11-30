package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.orders.BaseStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.Level;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static java.time.temporal.ChronoUnit.DAYS;

public class RebalanceHistoryManager extends SimulatedHistoryManager {

    private final BaseStrategy am;

    public RebalanceHistoryManager(PortfolioManager portfolioManager) {
        super(portfolioManager);
        this.am = portfolioManager.getStrategy();
    }

    @Override
    protected void startSimulation() {
        portfolioManager.startSimulation(priceCache, am.getOrderStatusController());
    }

    protected void endSimulation() {
        am.close();
    }
    

    protected void presetDay(LocalDateTime today, Portfolio portfolio) {
        if (today.getDayOfMonth() == 1 && portfolio.getMonthlyDeposit() != 0) {
            portfolio.setCashValue(portfolio.getCashValue() + portfolio.getMonthlyDeposit());
            log.info("Monthly deposit added ($" + portfolio.getMonthlyDeposit() + ")");
        }
    }

    @Override
    protected void simulateDay(Portfolio portfolio, LocalDateTime lastDay, LocalDateTime today)
            throws InsufficientCashException, InvalidOrderTypeException, RunnableException, OrderIdException,
            UnsupportedOrderActionException, InvalidOrderQuantityException, HasOpenOrderException, MarketIsClosedException,
            InvalidOrderSizeException, NoPortfolioException {
        portfolioManager.getSimulator().executePendingOrders(lastDay, today);

        if (portfolio.getRunState().isDueByDate() || am.shouldRun()) {
            changeHistory.put(today, portfolio, "before");
        }
        am.runStrategy();
        if (am.getOrdersPlacedCount() > 0) {
            changeHistory.put(today, portfolio, null);
        }
    }

    public void sendAssetReportPeriod(String fundCode, LocalDateTime start, LocalDate end, String mode)
            throws RunnableException, NoPriceException, IOException, URISyntaxException {
        int days = (int) DAYS.between(start.toLocalDate(), end);
        sendAssetReport(fundCode, start, days, mode);
    }

    private void sendAssetReport(String fundCode, LocalDateTime start, int days, String mode)
            throws RunnableException, NoPriceException,
            IOException, URISyntaxException {
        Portfolio portfolio = portfolioManager.getPortfolio();
        portfolioManager.startSimulation(priceCache, ibWrapper.getOrderStatusController());
        portfolio.getRunState().setProcessingDateTime(start);
        portfolio.getRunState().setLastRebalance((String) null);

        fetchHistory(start, days);

        history.clear();
        changeHistory.clear();
        for (int day = 0; day < days; day++) {
            LocalDateTime today = start.plusDays(day);
            portfolio.getRunState().setProcessingDateTime(today);
            log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateNumbersOnlyFormatter.format(today));

            portfolio.resetPrices();
            if (setHistoricalData(today, true, false) && isMarketOpen(today)) {
                portfolio.adjustMultipliers();
                portfolio.updateTotalMarketValue();
                history.put(today, portfolio, "before");
                portfolio.printBasics(Level.DEBUG);
                portfolio.sendAssetReport(fundCode, mode);
            } else {
                log.warn("Could not update historical data, will skip today");
            }
        }
    }

}