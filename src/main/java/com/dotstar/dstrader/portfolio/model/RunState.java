package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static java.time.temporal.ChronoUnit.DAYS;

public class RunState {

    // create an enum for the phase
    public enum Phase {
        CREATED("Created"),
        ACCOUNTS_LISTED("Accounts Listed"),
        ACCOUNT_UPDATED("Account Updated"),
        PLAN_CREATED("Plan Created"),
        PLAN_EXECUTED("Plan Executed"),
        ACCOUNT_UPDATED_AFTER_TRADE("Account Updated After Trade"),
        ACCOUNT_UPDATE_SKIPPED_AFTER_TRADE("Account Update SKIPPED After Trade"),
        STATE_RESTORED("State Restored"),
        PLAN_SKIPPED("Plan SKIPPED"),
        PLAN_FAILED("Plan Failed");

        private final String displayName;

        Phase(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }
    private transient Phase phase = Phase.CREATED;

    static Logger log = LogManager.getLogger("RunState");

    protected String lastRebalance = "2000-01-01";
    protected transient LocalDate nextUpdate;
    private transient LocalDateTime processingDateTime;
    private String processingDateTimeString;

    private int rebalancePeriod;
    private final int recencyThreshold = 10;

    public void setPhase(Phase phase) {
        this.phase = phase;
        RunReport.info("Run state phase: " + this.phase);
    }
    public Phase getPhase() {
        RunReport.info("Run state phase: " + this.phase);
        return phase;
    }

    public int getRebalancePeriod() {
        return rebalancePeriod;
    }

    public void setRebalancePeriod(int rebalancePeriod) {
        this.rebalancePeriod = rebalancePeriod;
    }

    public String getLastRebalance() {
        return lastRebalance;
    }
    public LocalDate getLastRebalanceAsDate() {
        return LocalDate.parse(this.lastRebalance, PortfolioUtils.dateDashFormatter);
    }

    public void setLastRebalance(LocalDate date) {
        if (date != null) {
            setLastRebalance(PortfolioUtils.dateDashFormatter.format(date));
        } else {
            lastRebalance = null;
        }
        calculateNextUpdate();
    }

    public void setLastRebalance(String lastRebalance) {
        this.lastRebalance = lastRebalance;
        calculateNextUpdate();
    }


    public void setProcessingDateTime(LocalDateTime processingDateTime) {
        this.processingDateTime = processingDateTime;
        if (processingDateTime != null) {
            processingDateTimeString = PortfolioUtils.dateTimeDashFormatter.format(processingDateTime);
        }
    }

    public LocalDateTime getProcessingDateTime() {
        if (processingDateTime == null && processingDateTimeString != null) {
            log.debug(processingDateTimeString);
            processingDateTime = LocalDateTime.parse(processingDateTimeString, PortfolioUtils.dateTimeDashFormatter);
        }
        return processingDateTime;
    }

    public String getProcessingDateTimeString() {
        return processingDateTimeString;
    }

    public synchronized void setNextUpdate(LocalDate nextUpdate) {
        this.nextUpdate = nextUpdate;
    }

    public LocalDate getNextUpdate() {
        return nextUpdate;
    }


    public void calculateNextUpdate() {
        // TODO Test null lastRebalance
        if (lastRebalance != null) {
            LocalDate lastRebalance = getLastRebalanceAsDate();
            LocalDate newYear = LocalDate.ofYearDay(lastRebalance.getYear(), 1);

            int doy = (int) DAYS.between(newYear, lastRebalance);
            int rem = doy % rebalancePeriod;
            int left = rebalancePeriod - rem;
            setNextUpdate(lastRebalance.plusDays(left));

            if (getNextUpdate().getYear() > lastRebalance.getYear()) { // force jan 1st
                setNextUpdate(LocalDate.ofYearDay(getNextUpdate().getYear(), 1));
            }
        } else {
            setNextUpdate(processingDateTime.toLocalDate());
        }
    }

    public long cycleDay() {
        // TODO Test cycle day more
        if (getProcessingDateTime() != null && getNextUpdate() != null) {
            return DAYS.between(getProcessingDateTime().toLocalDate(), getNextUpdate());
        }
        return 0;
    }

    public boolean isDueByDate() {
        boolean isDue = getProcessingDateTime().toLocalDate().compareTo(getNextUpdate()) >= 0;
        if (isDue) {
            log.info("isDueByDate " + getNextUpdate() + " processingDate " + getProcessingDateTime() + " " + isDue);
        }
        RunReport.info("isDueByDate nextUpdate=" + getNextUpdate() + " processingDate=" + getProcessingDateTime() +
                (isDue? " IS DUE": " NOT YET"));
        return isDue;
    }

    public void printBasics(Level level) {
        log.log(level, " nextUpdate=" + nextUpdate + " proc=" + processingDateTimeString);
    }

    public void report() {
        RunReport.info("Next Update=" + nextUpdate);
        RunReport.info("Processing Date=" + processingDateTimeString);
        RunReport.info("Last Rebalance=" + lastRebalance);
    }

    public void restoreClone(RunState runState) {
        this.nextUpdate = runState.nextUpdate;
        this.processingDateTime = runState.processingDateTime;
    }

    public void updateRebalanceDate() {
        setLastRebalance(getProcessingDateTime().toLocalDate());
    }

    public void validate() throws ConfigurationException {
        if (rebalancePeriod > 185) {
            log.warn("Rebalance will always happen in the beginning of the year, " +
                    "so this configuration may need review rebalancePeriod " + rebalancePeriod);
//            throw new ConfigurationException("Rebalance period must be less than 185 days: " + rebalancePeriod);
        }
    }

    public long daysSinceRebalance() {
        return DAYS.between(getLastRebalanceAsDate(), getProcessingDateTime().toLocalDate());
    }

    public boolean isRebalancedRecently() {
        long diff = daysSinceRebalance();
        boolean ret = diff <= recencyThreshold;
        log.debug("isRebalancedRecently diff=" + diff + " >> " + ret);
        return ret;
    }

    public void reset() {
        lastRebalance = "2000-01-01";
        nextUpdate = null;
        processingDateTime = null;
        processingDateTimeString = null;
        rebalancePeriod = 0;
    }
}
