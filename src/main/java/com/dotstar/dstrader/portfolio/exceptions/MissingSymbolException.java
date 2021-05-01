package com.dotstar.dstrader.portfolio.exceptions;

public class MissingSymbolException extends Exception {
    public MissingSymbolException(String symbol) {
        super(symbol);
    }
}
