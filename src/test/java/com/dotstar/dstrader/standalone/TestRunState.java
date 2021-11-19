package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.MissingSymbolException;
import com.dotstar.dstrader.portfolio.model.RunState;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Test
public class TestRunState {
    @DataProvider(name="dates")
    public Object[][] dpDates() {
        return new Object[][]{
                //  {symb, tgt%, devi},  total, totcost
                {15, "2021-01-02", "2021-01-16"},
                {15, "2021-01-05", "2021-01-16"},
                {15, "2021-01-16", "2021-01-31"},
                {15, "2021-01-17", "2021-01-31"},
                {15, "2021-01-31", "2021-02-15"},
                {15, "2021-02-01", "2021-02-15"},
                {180, "2020-12-29", "2021-01-01"},
                {180, "2021-01-01", "2021-06-30"},
                {180, "2021-01-02", "2021-06-30"},
                {180, "2021-06-29", "2021-06-30"},
                {180, "2021-06-30", "2021-12-27"},
                {180, "2021-07-01", "2021-12-27"},
                {180, "2021-12-26", "2021-12-27"},
                {180, "2021-12-27", "2022-01-01"},
                {180, "2021-12-28", "2022-01-01"},
        };
    }

    @Test(dataProvider = "dates")
    public void testNextRebalance(int rebalancePeriod, String lastRebalance, String expected) {
        RunState runState = new RunState();
        runState.setRebalancePeriod(rebalancePeriod);
        runState.setLastRebalance(LocalDate.parse(lastRebalance));
        runState.calculateNextUpdate();
        Assert.assertEquals(PortfolioUtils.dateDashFormatter.format(runState.getNextUpdate()), expected);
    }

    public void testCycleDay() {
        RunState runState = new RunState();
        runState.cycleDay();
        LocalDate date = LocalDate.of(2000,03, 31);
        runState.setNextUpdate(date);
        runState.cycleDay();
        LocalDateTime datetime = LocalDate.of(2000,04, 2).atTime(10,0);

        // throwed exception
        runState.setProcessingDateTime(datetime);
        runState.cycleDay();
    }

    @DataProvider(name="isDue")
    public Object[][] dpIsDue() {
        return new Object[][]{
                //days, isDue
                {    0, false},
                {    1, false},
                {   -1, true},
        };
    }

    @Test(dataProvider = "isDue")
    public void testIsDueByDate(int days, boolean expected) {
        LocalDateTime today = LocalDateTime.parse("2021-01-01T10:00:00");
        LocalDate dt = today.toLocalDate().plusDays(days);
        RunState runState = new RunState();
        runState.setRebalancePeriod(10);
        runState.setLastRebalance(dt);
        runState.setProcessingDateTime(today);
        runState.calculateNextUpdate();
        Assert.assertEquals(runState.isDueByDate(), expected);
    }

}
