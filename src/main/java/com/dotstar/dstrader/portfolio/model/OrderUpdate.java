package com.dotstar.dstrader.portfolio.model;

import com.ib.client.OrderStatus;
import com.ib.client.OrderType;
import com.ib.client.Types.Action;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderUpdate {
    private int orderId;
    private double filled;
    private int permId;
    private int parentId;
    private int clientId;
    private OrderStatus status;
    private double avgFillPrice;
    private double lastFillPrice;
    private String whyHeld;
    private double mktCapPrice;
    private double remaining;
    private String symbol;
    private OrderType orderType;
    private Action action;


    public boolean canCancel() {
        switch (status) {
            case Cancelled, ApiCancelled, PendingCancel -> {
                return true;
            }
        }
        return false;
    }

    public boolean isOpen() {
        switch (status) {
            // Pending cancel can happen during closed mkt hours and hang for a while
            case Cancelled, ApiCancelled, Filled, PendingCancel -> {
                return false;
            }
        }
        return true;
    }
}
