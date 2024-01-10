package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class PortfolioConfig {
    protected double cashReserveTarget;
    protected double cashTarget;
    protected RunState runState = new RunState();

    private transient boolean validateTradingHours = true;

    static final Logger log = LogManager.getLogger();
    private String tag;
    private double maxSingleOrder;
    private double minimumOrder=10.0;
    private String strategyName;
    private double maxCashLastYear;

    public double getCashReserveTarget() {
        return cashReserveTarget;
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

    public double getCashTarget() {
        return cashTarget;
    }

    public void setCashTarget(double cashTarget) {
        this.cashTarget = cashTarget;
    }


    public String getTag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public boolean hasTag(String tag) {
        return tag == null || tag.equals(this.tag);
    }

    public boolean shouldValidateTradingHours() {
        return validateTradingHours;
    }

    public void setValidateTradingHours(boolean validateTradingHours) {
        this.validateTradingHours = validateTradingHours;
    }

    public void setRunState(RunState runState) {
        this.runState = runState;
        runState.calculateNextUpdate();
    }

    public double getMaxSingleOrder() {
        return maxSingleOrder;
    }

    public void setMaxSingleOrder(double maxSingleOrder) {
        this.maxSingleOrder = maxSingleOrder;
    }

    public double getMinimumOrder() {
        return minimumOrder;
    }

    protected void setMinimumOrder(double minimum_order) {
        this.minimumOrder = minimum_order;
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

    public String getStrategyName() {
        return strategyName;
    }

    public void setStrategyName(String strategyName) {
        this.strategyName = strategyName;
    }

    public void setMaxCashLastYear(double maxCashLastYear) {
        this.maxCashLastYear = maxCashLastYear;
    }

    public double getMaxCashLastYear() {
        return maxCashLastYear;
    }
}
