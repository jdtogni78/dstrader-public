package com.dotstar.dstrader.portfolio.exceptions;

import com.ib.client.Order;

public class InvalidOrderTypeException extends Exception {
    public InvalidOrderTypeException(Order order) {
        super("Invalid Order type " + order.orderType() + " in order " + order.orderId());
    }

    public InvalidOrderTypeException(String message) {
        super(message);
    }
}
