package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.report.AllocationSnapshot;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.Synchronized;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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

    @Getter protected String lastRebalance = "2000-01-01";
    @Getter @Setter(onMethod_={@Synchronized}) protected transient LocalDate nextUpdate;
    private transient LocalDateTime processingDateTime;
    @Getter private String processingDateTimeString;
    @Setter @Getter private int rebalancePeriod = 60;
    private final int recencyThreshold = 10;

    // Allocation history for charting (persisted)
    private static final int MAX_HISTORY_DAYS = 60;
    @Getter private List<AllocationSnapshot> allocationHistory = new ArrayList<>();

    public void setPhase(Phase phase) {
        this.phase = phase;
        RunReport.info("Run state phase: " + this.phase);
    }
    public Phase getPhase() {
        RunReport.info("Run state phase: " + this.phase);
        return phase;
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

    public void calculateNextUpdate() {
        // TODO Test null lastRebalance
        if (lastRebalance != null) {
            LocalDate lastRebalanceTmp = getLastRebalanceAsDate();
            LocalDate newYear = LocalDate.ofYearDay(lastRebalanceTmp.getYear(), 1);

            int doy = (int) DAYS.between(newYear, lastRebalanceTmp);
            int rem = doy % rebalancePeriod;
            int left = rebalancePeriod - rem;
            setNextUpdate(lastRebalanceTmp.plusDays(left));

            if (getNextUpdate().getYear() > lastRebalanceTmp.getYear()) { // force jan 1st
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
        rebalancePeriod = 60;
    }

    /**
     * Add an allocation snapshot to history.
     * Automatically prunes old entries beyond MAX_HISTORY_DAYS.
     */
    public void addAllocationSnapshot(AllocationSnapshot snapshot) {
        if (allocationHistory == null) {
            allocationHistory = new ArrayList<>();
        }

        // Remove any existing snapshot for the same date
        String date = snapshot.getDate();
        allocationHistory.removeIf(s -> s.getDate().equals(date));

        // Add new snapshot
        allocationHistory.add(snapshot);

        // Prune old entries
        if (allocationHistory.size() > MAX_HISTORY_DAYS) {
            // Sort by date and keep most recent
            allocationHistory.sort((a, b) -> b.getDate().compareTo(a.getDate()));
            while (allocationHistory.size() > MAX_HISTORY_DAYS) {
                allocationHistory.remove(allocationHistory.size() - 1);
            }
        }

        log.debug("Allocation history now has " + allocationHistory.size() + " entries");
    }

    /**
     * Clear allocation history.
     */
    public void clearAllocationHistory() {
        if (allocationHistory != null) {
            allocationHistory.clear();
        }
    }
}
