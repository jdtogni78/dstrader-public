package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.InsufficientCashException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderActionException;
import com.dotstar.dstrader.portfolio.exceptions.InvalidOrderSizeException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class Plan {
    private List<StockOrder> orders = new ArrayList<>();

    public void reportPlan() {
        RunReport.log.info("### Plan Report Start");
        orders.forEach(so -> {
            so.report();
        });
        RunReport.log.info("### Plan Report End");
    }

    public void add(StockOrder stockOrder) {
        orders.add(stockOrder);
    }

    public String json() {
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        List<String> obj = orders.stream().map(so ->
                "symbol:" + so.stockInfo.getSymbol() + " " +
                        "action:" + so.order.action() + " " +
                        "orderType:" + so.order.orderType() + " " +
                        "quantity:" + so.order.totalQuantity() + " " +
                        "price:" + so.stockInfo.getPrice() + " " +
                        "multiplier:" + so.stockInfo.getMultiplier() + " " +
                        "total:" + so.stockInfo.getPriceOf(so.order.totalQuantity())
        ).collect(Collectors.toList());
        return gson.toJson(obj);
    }

    public List<StockOrder> getOrders() {
        return orders;
    }

    public void validate() throws InvalidOrderActionException, InvalidOrderSizeException {
        for (StockOrder so : orders) {
            so.validateOrder();
        }
    }

    public double calculateCashRequired() {
        double cashRequired = 0;
        for (StockOrder so : orders) {
            if (so.order.action().toString().equals("BUY")) {
                cashRequired += so.stockInfo.getPriceOf(so.order.totalQuantity());
            }
        }
        return cashRequired;
    }

    public void remove(StockOrder so) {
        orders.remove(so);
    }
}
