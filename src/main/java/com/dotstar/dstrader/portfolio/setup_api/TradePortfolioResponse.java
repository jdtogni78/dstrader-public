package com.dotstar.dstrader.portfolio.setup_api;

import lombok.AllArgsConstructor;

import java.util.List;

@AllArgsConstructor
public class TradePortfolioResponse {
    public boolean success;
    public TradePortfolio data;
//    public List<TradePortfolio> data;
    public String message;
}
