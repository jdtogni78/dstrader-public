package com.dotstar.dstrader.portfolio.setup_api;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public class TradePortfolioArrayResponse {
    public boolean success;
    public TradePortfolio[] data;
    public String message;
}
