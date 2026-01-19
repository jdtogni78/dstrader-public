package com.dotstar.dstrader.portfolio.setup_api;

import com.dotstar.dstrader.portfolio.exceptions.APIException;
import com.dotstar.dstrader.portfolio.utils.HTTPUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.IOException;
import java.net.URISyntaxException;
import java.util.List;

@AllArgsConstructor
@Getter
public class TradePortfolio {
    public int id;
    public int portfolio_id;
    public String start_dt;
    public String end_dt;
    public String account_name;
    public String nickname;
    public String strategy_name;
    public double cash_target;
    public double cash_reserve_target;
    public double max_single_order;
    public double minimum_order;
    public double max_cash_last_year;
    public String source;
    public String mode;
    public int rebalance_period;
    public String updated_at;
    public String created_at;

    public List<Item> items;

    @AllArgsConstructor
    public static class Item {
        public int id;
        public String symbol;
        public String type;
        public double target_share;
        public double deviation_trigger;
    }

    public static TradePortfolio[] getAllTradePortfolios() throws IOException, URISyntaxException, APIException {
        HTTPUtils post = new HTTPUtils();
        String mode = "portfolio_setup";
        ;
        TradePortfolioArrayResponse response = post.sendGet(mode, "", TradePortfolioArrayResponse.class);
        return validateArrayResponse(response);
    }

    public static TradePortfolio getTradePortfolio(String accountName) throws IOException, URISyntaxException, APIException {
        HTTPUtils post = new HTTPUtils();
        String mode = "portfolio_setup";
        TradePortfolioResponse response = post.sendGet(mode, accountName, TradePortfolioResponse.class);
        return validateResponse(response);
    }

    private static TradePortfolio validateResponse(TradePortfolioResponse response) throws APIException {
        if (response.success) {// && response.data.size() > 0) {
            return response.data;
        } else {
            throw new APIException(response.message);
        }
    }

    private static TradePortfolio[] validateArrayResponse(TradePortfolioArrayResponse response) throws APIException {
        if (response.success) {// && response.data.size() > 0) {
            return response.data;
        } else {
            throw new APIException(response.message);
        }
    }
}
