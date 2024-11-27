package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.exceptions.NoPriceException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import lombok.Getter;
import lombok.Setter;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.DayOfWeek;
import java.util.stream.Collectors;

import static java.time.temporal.ChronoUnit.DAYS;

public abstract class SimulatedHistoryManager extends HistoryManager {
    protected static final Logger log = LogManager.getLogger("HistoryManager");
    protected final PortfolioHistory changeHistory = new PortfolioHistory();
    @Getter protected final PortfolioHistory history = new PortfolioHistory();

    public SimulatedHistoryManager(PortfolioManager portfolioManager) {
        super(portfolioManager);
    }

    public void simulate(LocalDateTime start, LocalDateTime end) throws Exception {
        simulate(start, end, false);
    }

    public void simulate(LocalDateTime start, LocalDateTime end, boolean quiet) throws Exception {
        int days = (int) DAYS.between(start.toLocalDate(), end);
        simulate(start, days, quiet);
    }

    public void simulate(LocalDateTime start, int days) throws Exception {
        simulate(start, days, false);
    }
    public void simulate(LocalDateTime start, int days, boolean quiet) throws Exception {

        Portfolio portfolio = portfolioManager.getPortfolio();
        startSimulation();
        portfolio.getRunState().setProcessingDateTime(start);
        portfolio.getRunState().setLastRebalance((String) null);

        fetchHistory(start, days);

        history.clear();
        changeHistory.clear();
        LocalDateTime lastDay = null;
        for (int day = 0; day < days; day++) {
            LocalDateTime today = start.plusDays(day);
            portfolio.getRunState().setProcessingDateTime(today);
            if (!quiet)
                log.info("*** SIM DAY " + (day+1) + " " + PortfolioUtils.dateNumbersOnlyFormatter.format(today));

            presetDay(today, portfolio);

            if (!quiet)
                portfolio.printBasics(Level.DEBUG);
            portfolio.resetPrices();
            if (isMarketOpen(today) && setHistoricalData(today, false, quiet)) {
                simulateDayLoop(portfolio, today, lastDay);
                lastDay = today;
            } else {
                if (!quiet)
                    log.warn("Could not update historical data, will skip today");
            }
            portfolio.setMaxCashLastYear(
                    Math.max(portfolio.getCashTargetValue() + portfolio.getCashReserve(),
                            portfolio.getMaxCashLastYear()));
        }
    }

    protected void simulateDayLoop(Portfolio portfolio, LocalDateTime today, LocalDateTime lastDay) throws Exception {
        portfolio.adjustMultipliers();
        portfolio.updateTotalMarketValue();
        history.put(today, portfolio, "before");

        simulateDay(portfolio, lastDay, today);
        lastDay = today;
    }

    protected abstract void startSimulation();

    protected abstract void simulateDay(Portfolio portfolio, LocalDateTime lastDay, LocalDateTime today)
            throws Exception;

    protected abstract void presetDay(LocalDateTime today, Portfolio portfolio);

    protected boolean isMarketOpen(LocalDateTime today) {
        // TODO Implement and test market calendar
        // skip weekends for now
        return !today.getDayOfWeek().equals(DayOfWeek.SATURDAY) && !today.getDayOfWeek().equals(DayOfWeek.SUNDAY);
    }

    public PortfolioHistory getChanges() {
        return changeHistory;
    }

}