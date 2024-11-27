package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.EasyQuitterStrategy;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Test
public class TestBaseStrategy {

    public void testDefaultStrategy() {
        Portfolio portfolio = new Portfolio();
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager pm = new PortfolioManager(ibWrapper, portfolio);
        Assert.assertTrue(pm.getStrategy() instanceof SimpleRebalanceStrategy);

        portfolio.setStrategyName(EasyQuitterStrategy.NAME);
        pm = new PortfolioManager(ibWrapper, portfolio);
        Assert.assertTrue(pm.getStrategy() instanceof EasyQuitterStrategy);
    }

    @DataProvider(name="needsUpdate")
    public Object[][] dpNeedsUpdate() {
        return new Object[][]{
                //symb, mktval, tgt%, devi,  total, rebal, days, isDue, needs
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,    0, false, false, "Days since rebalance: 0\n\n"},
                {"SOXL", 110.0, 0.10, 0.01, 1000.0, false,   -1,  true, true,  "Was due by date\nDays since rebalance: 0\n\n"},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,     0, false, true,  "Needed rebalance: SOXL\nDays since rebalance: 0\n\n"},
                {"SOXL", 111.0, 0.10, 0.01, 1000.0, true,    -1,  true, true,  "Was due by date\nDays since rebalance: 0\n\n"},
        };
    }
    @Test(dataProvider = "needsUpdate")
    public void testNeedsUpdate(String symbol, double marketValue, double targetShare, double deviation,
                                double totalMarketValue, boolean rebalance,
                                int days, boolean isDue, boolean expected, String reasons) throws MissingSymbolException {

        LocalDateTime today = LocalDateTime.parse("2021-01-01T10:00:00");
        LocalDate dt = today.toLocalDate().plusDays(days);
        Portfolio p = new Portfolio();
        p.setCashValue(totalMarketValue-marketValue);
        StockInfo si = StockInfo.builder()
                .symbol(symbol)
                .targetShare(targetShare)
                .deviationTrigger(deviation)
                .position(1)
                .price(marketValue)
                .build();
        p.add(si);
        p.updateTotalMarketValue();

        RunState runState = p.getRunState();
        runState.setRebalancePeriod(10);
        runState.setLastRebalance(dt);
        runState.setProcessingDateTime(today);
        runState.calculateNextUpdate();

        Assert.assertEquals(si.getMarketValue(), marketValue);
        Assert.assertEquals(runState.isDueByDate(), isDue);
        Assert.assertEquals(si.needsRebalance(), rebalance);
        Assert.assertEquals(p.neededUpdate(), expected);
        Assert.assertEquals(p.getReasons(), reasons);
    }


}
