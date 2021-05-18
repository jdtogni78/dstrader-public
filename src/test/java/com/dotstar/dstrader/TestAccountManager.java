package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.AccountManager;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.RunnableWithException;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicReference;

@Test
public class TestAccountManager {
    public void testRunAt() throws RunnableException {
        AccountManager accountManager = new AccountManager(null);
        LocalTime now = LocalTime.of(10,0);
        LocalTime twsTime = now.plusHours(3);
        accountManager.updateAccountTime(twsTime.minusMinutes(1).format(PortfolioUtils.timeFormatter));

        // emulates zone & hour
        LocalTime when = now.plusMinutes(10);
        AtomicReference<LocalTime> time = new AtomicReference<>(twsTime);
        Assert.assertTrue(when.isAfter(time.get().minusHours(3)));

        RunnableWithException func = () -> {
            Assert.assertTrue(when.isAfter(time.get().minusHours(3)));
            time.set(time.get().plusMinutes(1));
            accountManager.updateAccountTime(time.get().format(PortfolioUtils.timeFormatter));
        };
        accountManager.runFuncAt(when, func);

        Assert.assertFalse(when.isAfter(time.get().minusHours(3)));
    }
}
