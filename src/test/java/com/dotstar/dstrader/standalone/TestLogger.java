package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.history.SimulatedHistoryManager;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.time.LocalDate;


@Test
public class TestLogger {
    public void testLogger() {
        log(IBWrapper.log);
        log(RunReport.getLogger());
    }

    private void log(Logger log) {
        log.traceEntry();
        log.debug("debug");
        log.info("info");
        log.error("error");
        log.traceExit();
    }

    public void testDate () {
        String d = "20181025  16:00:00";
        LocalDate date = SimulatedHistoryManager.convertHistoricalTime(d).toLocalDate();
        System.out.println("date = " + date);
        Assert.assertEquals(date.getYear(), 2018);
        Assert.assertEquals(date.getMonthValue(), 10);
        Assert.assertEquals(date.getDayOfMonth(), 25);

        String d2 = "20181025";
        LocalDate date2 = LocalDate.parse(d2, PortfolioUtils.dateNumbersOnlyFormatter);
        System.out.println("date2 = " + date2);
        Assert.assertEquals(date2.getYear(), 2018);
        Assert.assertEquals(date2.getMonthValue(), 10);
        Assert.assertEquals(date2.getDayOfMonth(), 25);
    }
}
