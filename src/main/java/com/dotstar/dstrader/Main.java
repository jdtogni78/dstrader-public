package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.AdjustmentManager;
import com.dotstar.dstrader.portfolio.Portfolio;

import java.util.List;

public class Main extends SimpleWrapper {

    public static void main(String[] args) {
	// write your code here
        SimpleWrapper wrapper = new SimpleWrapper();

        try {
            Portfolio portfolio = Portfolio.createPortfolio("portfolio.json");

            portfolio.accountManager().updateAccountList();
            portfolio.accountManager().updateCurrentAccount();
            portfolio.priceUpdateManager().updateMissingPrices();

            AdjustmentManager am = new AdjustmentManager(portfolio);
            am.updateOpenOrders();

            if (am.needsUpdate()) {
                List<StockOrder> orders = am.createRebalancePlan();
                am.executePlan(orders);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }


    }
}
