package com.dotstar.dstrader.portfolio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Contract;
import com.ib.client.Order;
import com.ib.client.Types;
import com.ib.contracts.StkContract;
import lombok.*;

@Getter
@Setter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class StockInfo {
    private transient Contract contract;
    private String symbol;
    private String type;

    private static int nextId = 100;
    @Builder.Default
    private int id = nextId++;

    private double marketValue;
    private double position;
    private double price;
    private TickType priceType;

    private double currentShare;

    private double targetShare;
    private double deviationTrigger;

    public void setContract(Contract contract) {
        this.contract = contract;
        this.symbol = contract.symbol();
    }

    public void resetPrice() {
        price = 0;
        priceType = null;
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
            this.price = price;
        }
    }

    public boolean needsRebalance(double totalMarketValue) {
        double curShare = marketValue/totalMarketValue;
        double low = targetShare - deviationTrigger;
        double high = targetShare + deviationTrigger;
        double err = 0.0001;
        boolean isLow  = curShare < low - err;
        boolean isHigh = curShare > high + err;
        System.out.println(this.json());
        System.out.printf("needsRebalance cur=%f low=%f isLow=%b high=%f isHigh=%b%n", curShare, low, isLow, high, isHigh);
        return isLow || isHigh;
    }

    public Order rebalance(double totalMarketValue) {
        double targetValue = targetShare * totalMarketValue;
        double change = targetValue - marketValue;
        int quantity = (int) Math.round(change/price);
        System.out.printf("mktVal=%f tgtVal=%f change=%f price=%f qty=%d%n",
                marketValue, targetValue, change, price, quantity);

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

}
