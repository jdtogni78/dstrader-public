package com.dotstar.dstrader.portfolio.exceptions;

public class RunnableException extends Exception {
    public RunnableException(String message) {
        super(message);
    }
    public RunnableException(String message, Throwable cause) {
        super(message, cause);
    }
}
