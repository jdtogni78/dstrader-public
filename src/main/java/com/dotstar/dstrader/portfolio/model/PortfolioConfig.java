package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Getter
@Setter
public class PortfolioConfig {
    protected double cashReserveTarget;
    protected double cashTarget;
    protected RunState runState = new RunState();

    @Getter(AccessLevel.NONE)
    private transient boolean validateTradingHours = true;

    static final Logger log = LogManager.getLogger("PortfolioConfig");

    private String tag = "";
    private double maxSingleOrder;
    private double minimumOrder=10.0;
    private String strategyName;
    private double maxCashLastYear;
    private String mode = "STD";

    public boolean shouldUseMaxCashLastYear() {
        return mode != null && mode.equals("MAX");
    }

    public void setCashReserveTarget(double cashReserveTarget) throws ConfigurationException {
        this.cashReserveTarget = cashReserveTarget;
        validate();
    }

    public void validate() throws ConfigurationException {
        if (cashTarget < cashReserveTarget) {
            log.error("Cash reserve (" + cashReserveTarget + ") must be smaller than cash target: " + cashTarget);
            throw new ConfigurationException("Cash reserve (" + cashReserveTarget + ") must be smaller than cash target: " + cashTarget);
        }

        runState.validate();
    }

    public void addTag(String tag) {
        if (tag == null) return;
        this.tag += "|" + tag + "|";
    }

    public boolean matchTag(String tag) {
        return tag == null && this.tag == null ||
                (tag != null && this.tag != null && this.tag.contains("|" + tag + "|"));
    }

    public boolean shouldValidateTradingHours() {
        return validateTradingHours;
    }

    public void setRunState(RunState runState) {
        this.runState = runState;
        runState.calculateNextUpdate();
    }

    public void validateSetup() throws ConfigurationException {
        int rebalancePeriod = runState.getRebalancePeriod();
        if (minimumOrder   <= 0.0)
            throw new ConfigurationException("minimumOrder cannot be zero or negative (" + minimumOrder + ")");
        if (maxSingleOrder <= 0.0)
            throw new ConfigurationException("maxSingleOrder cannot be zero or negative (" + maxSingleOrder + ")");
        if (maxSingleOrder >  1.0)
            throw new ConfigurationException("maxSingleOrder cannot be more than 100% (" + maxSingleOrder + ")");
        if (rebalancePeriod <= 7)
            throw new ConfigurationException("rebalance period cannot be less than 1 week (" + rebalancePeriod + ")");
        if (rebalancePeriod > 365)
            throw new ConfigurationException("rebalance period cannot be more than a year (" + rebalancePeriod + ")");
    }

    void reset() {
        runState.reset();
        tag = "";
        cashReserveTarget = 0;
        cashTarget = 0;
        maxSingleOrder = 0;
        minimumOrder = 0;
        strategyName = null;
        maxCashLastYear = 0;
        mode = "STD";
    }
}
