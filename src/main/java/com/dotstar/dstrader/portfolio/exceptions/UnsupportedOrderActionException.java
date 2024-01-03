package com.dotstar.dstrader.portfolio.exceptions;

import com.ib.client.Order;

public class UnsupportedOrderActionException extends Exception {
    public UnsupportedOrderActionException(Order order) {
        super("invalid order action " + order.action() + " on order id " + order.orderId());
    }
}
