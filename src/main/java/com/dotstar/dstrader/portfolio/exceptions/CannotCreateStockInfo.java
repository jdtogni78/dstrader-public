package com.dotstar.dstrader.portfolio.exceptions;

public class CannotCreateStockInfo extends RunnableException {
    public CannotCreateStockInfo(String message) {
        super(message);
    }
    public CannotCreateStockInfo(String message, Exception cause) {
        super(message, cause);
    }
}
