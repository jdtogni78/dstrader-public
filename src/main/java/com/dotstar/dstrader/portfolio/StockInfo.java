package com.dotstar.dstrader.portfolio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Contract;
import com.ib.client.Order;
import com.ib.client.Types;
import com.ib.contracts.StkContract;
import lombok.*;
import org.apache.log4j.LogManager;
import org.apache.log4j.Logger;

@Getter
@Setter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class StockInfo {
    private transient Contract contract;
    private transient Portfolio portfolio;

    private String symbol;
    private String type;

    private static int nextId = 100;
    @Builder.Default
    private int id = nextId++;

    private double position;
    private double price;
    private TickType priceType;

    private double targetShare;
    private double deviationTrigger;

    static final Logger log = LogManager.getLogger("StockInfo");
    private transient String headTimestamp;

    public void setContract(Contract contract) {
        this.contract = contract;
        this.symbol = contract.symbol();
    }

    public void nextId() {
        id = nextId++;
    }
    public void resetPrice() {
        price = 0;
        priceType = null;
    }

    public void setPosition(double position) {
        this.position = position;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public double getMarketValue() {
        return position * price;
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
        log.debug(this.json());
        if (isHigh || isLow) {
            log.info("needsRebalance "+symbol+
                    (portfolio != null?" cycleDay=" +portfolio.cycleDay():"") +
                    " cur="+curShare+" low="+low+" isLow="+isLow+" high="+high+" isHigh="+ isHigh);
        }
        return isLow || isHigh;
    }

    public Order rebalance(double totalMarketValue) {
        double targetValue = targetShare * totalMarketValue;
        double change = targetValue - getMarketValue();
        int quantity = (int) Math.round(change/price);
        log.debug("rebalance mktVal="+getMarketValue()+" tgtVal="+targetValue+" change="+change+" price="+price+" qty="+quantity);

        if (quantity == 0) { return null; }

        Order order = new Order();
        order.action(change > 0 ? Types.Action.BUY : Types.Action.SELL);
        order.orderType("MKT");
        order.totalQuantity(Math.abs(quantity));

        return order;
    }

    public String json() {
        //setPrettyPrinting().
        Gson gson = new GsonBuilder().serializeNulls().create();
        return gson.toJson(this);
    }

    public void afterLoad() {
        if (contract == null) {
            createContract();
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

    public double getCurrentShare() throws Exception {
        if (portfolio == null) {
            throw new Exception("Portfolio must be associated");
        }
        return portfolio.totalMarketValue == 0 ? 0 : getMarketValue() / portfolio.totalMarketValue;
    }

    public String getHeadTimestamp() {
        return headTimestamp;
    }

    public void setHeadTimestamp(String headTimestamp) {
        this.headTimestamp = headTimestamp;
    }
}
