package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Contract;
import com.ib.client.Order;
import com.ib.client.Types;
import com.ib.contracts.StkContract;
import lombok.*;
import org.apache.log4j.LogManager;
import org.apache.log4j.Logger;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class StockInfo {
    static final Logger log = LogManager.getLogger("StockInfo");

    private transient Contract contract;
    private transient Portfolio portfolio;

    private static int nextId = 100;
    @Builder.Default
    private int id = nextId++;

    private String symbol;
    private String type;
    private double position;
    private double price;
    private TickType priceType;

    private double targetShare;
    private double deviationTrigger;

    @Builder.Default
    private double multiplier = 1.0;

    private transient String headTimestamp;
    private transient double oldPrice;

    public void setContract(Contract contract) {
        this.contract = contract;
        this.symbol = contract.symbol();
    }

    public void nextId() {
        id = nextId++;
    }
    public void resetPrice() {
        if (price != 0) {
            oldPrice = price;
        }
        price = 0;
        priceType = null;
    }

    public void setPosition(double position) {
        this.position = position;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public void setPrice(double price, TickType priceType) {
        boolean change = false;
        if (this.priceType != null) {
            switch (this.priceType) {
                case DELAYED_CLOSE_PRICE:
                    change |= (priceType == TickType.DELAYED_CLOSE_PRICE);
                case CLOSE_PRICE:
                    change |= (priceType == TickType.CLOSE_PRICE);
                case DELAYED_LAST_PRICE:
                    change |= (priceType == TickType.DELAYED_LAST_PRICE);
                case LAST_PRICE:
                    change |= (priceType == TickType.LAST_PRICE);
            }
        } else {
            change = true;
        }
        if (change) {
            this.priceType = priceType;
            setPrice(price);
        }
    }

    public boolean needsRebalance() {
        if (portfolio == null) {
            return false;
        }
        double curShare = portfolio.totalMarketValue == 0 ? 0 : getMarketValue()/portfolio.totalMarketValue;
        double low = targetShare - deviationTrigger;
        double high = targetShare + deviationTrigger;
        double err = 0.0001;
        boolean isLow  = curShare < low - err;
        boolean isHigh = curShare > high + err;
        log.debug(PortfolioUtils.jsonString(this));
        if (isHigh || isLow) {
            log.info("needsRebalance "+symbol+
                    (portfolio != null?" cycleDay=" +portfolio.cycleDay():"") +
                    " cur="+curShare+" low="+low+" isLow="+isLow+" high="+high+" isHigh="+ isHigh);
        }
        RunReport.log.info(symbol + " value=" + getMarketValue() + " currentShare="+curShare+" (low="+low+", high="+high+")"
                + (isHigh || isLow? " NEEDS REBALANCE":""));
        return isLow || isHigh;
    }

    public Order rebalance(double totalMarketValue) {
        double targetValue = targetShare * totalMarketValue;
        double change = targetValue - getMarketValue();
        int quantity = (int) Math.round(change/price);
        log.debug("rebalance mktVal="+getMarketValue()+" tgtVal="+targetValue+" change="+change+" price="+price+
                " multiplier="+multiplier+" qty="+quantity);

        if (quantity == 0) { return null; }

        Order order = new Order();
        order.action(change > 0 ? Types.Action.BUY : Types.Action.SELL);
        order.orderType("MKT");

        // enforce orders execute while the information is fresh
        if (type.equals("fund")) {
            order.tif(Types.TimeInForce.GTD);
            // TODO Test order on friday
            LocalDateTime date = LocalDateTime.from(portfolio.getProcessingDateTime().plusDays(2));
            order.goodTillDate(PortfolioUtils.dateTimeFormatter.format(date));
        } else {
            order.tif(Types.TimeInForce.DAY);
        }
        order.totalQuantity(Math.abs(quantity));

        return order;
    }

    public void afterLoad() {
        if (contract == null) {
            createContract();
        }
    }

    public void adjustMultiplier() {
        if (portfolio.isSimulation()) {
            if (oldPrice != 0 && price != 0 && multiplier != 1) {
                // lets say
                // marketValue=1000, qty=100, old price=10, mult=3
                // price=11, change=1, adjustedPrice=13
                // adjusted mv=1300, so position=1300/11
                // this way we dont need to mess w price
                double change = (price - oldPrice);
                double adjustedPrice = change * multiplier + oldPrice;
                double adjustedMarketValue = position * adjustedPrice;
                double adjustedPosition = adjustedMarketValue / price;
                setPosition(adjustedPosition);
            }
        }
    }

    public Contract getContract() {
        if (contract == null) {
            createContract();
        }
        return contract;
    }

    private void createContract() {
        switch (type) {
            case "stock" -> StockContract(symbol);
            case "fund" -> MutualFund(symbol);
        }
    }

    public StockInfo StockContract(String symbol) {
        this.setContract(new StkContract(symbol));
        return this;
    }

    public StockInfo MutualFund(String symbol) {
        Contract contract = new Contract();
        contract.symbol(symbol);
        contract.secType("FUND");
        contract.exchange("FUNDSERV");
        contract.currency("USD");
        this.setContract(contract);
        return this;
    }

    public double getCurrentShare() throws NoPortfolioException {
        if (portfolio == null) {
            throw new NoPortfolioException("Portfolio must be associated");
        }
        return portfolio.totalMarketValue == 0 ? 0 : getMarketValue() / portfolio.totalMarketValue;
    }

    public String getHeadTimestamp() {
        return headTimestamp;
    }

    public void setHeadTimestamp(String headTimestamp) {
        this.headTimestamp = headTimestamp;
    }

    public double getMarketValue() {
        return position * price;
    }

    public double getPriceOf(double totalQuantity) {
        return price * totalQuantity;
    }

    public void report() {
        RunReport.log.info("symbol=" + symbol + " position=" + position + " price=" + price + " marketValue=" + getMarketValue());
        try {
            RunReport.log.info("currentShare=" + getCurrentShare() + " targetShare=" + targetShare + " deviationTrigger=" + deviationTrigger);
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (priceType != TickType.LAST_PRICE) {
            RunReport.log.info("priceType=" + priceType);
        }
        if (multiplier != 1) {
            RunReport.log.info("multiplier=" + multiplier);
        }
    }
}
