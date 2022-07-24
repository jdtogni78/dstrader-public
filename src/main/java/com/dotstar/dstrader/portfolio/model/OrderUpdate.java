package com.dotstar.dstrader.portfolio.model;

import com.ib.client.OrderStatus;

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

    public void setOrderId(int orderId) {
        this.orderId = orderId;
    }

    public int getOrderId() {
        return orderId;
    }

    public void setFilled(double filled) {
        this.filled = filled;
    }

    public double getFilled() {
        return filled;
    }

    public void setPermId(int permId) {
        this.permId = permId;
    }

    public int getPermId() {
        return permId;
    }

    public void setParentId(int parentId) {
        this.parentId = parentId;
    }

    public int getParentId() {
        return parentId;
    }

    public void setClientId(int clientId) {
        this.clientId = clientId;
    }

    public int getClientId() {
        return clientId;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public double getAvgFillPrice() {
        return avgFillPrice;
    }

    public void setAvgFillPrice(double avgFillPrice) {
        this.avgFillPrice = avgFillPrice;
    }

    public double getLastFillPrice() {
        return lastFillPrice;
    }

    public void setLastFillPrice(double lastFillPrice) {
        this.lastFillPrice = lastFillPrice;
    }

    public void setWhyHeld(String whyHeld) {
        this.whyHeld = whyHeld;
    }

    public String getWhyHeld() {
        return whyHeld;
    }

    public void setMktCapPrice(double mktCapPrice) {
        this.mktCapPrice = mktCapPrice;
    }

    public double getMktCapPrice() {
        return mktCapPrice;
    }

    public void setRemaining(double remaining) {
        this.remaining = remaining;
    }

    public double getRemaining() {
        return remaining;
    }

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
