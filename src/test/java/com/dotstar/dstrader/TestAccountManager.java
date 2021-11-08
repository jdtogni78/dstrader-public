package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.AccountManager;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.NoAccountException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.OrderUpdate;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Test
public class TestAccountManager {

    private int timeout = 5*1000;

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
        accountManager.runFuncAt(when, func, () -> {
            Assert.assertFalse(when.isAfter(time.get().minusHours(3)));
        });
    }

    @Test(enabled = false)
    public void testUpdateAccountList() throws RunnableException, NoAccountException {
        PortfolioManager portfolioManager = new PortfolioManager();
        portfolioManager.accountManager().accountListTimeout = 2*1000; // TODO create setter & restore
        IBWrapper.mainWrapper().reconnect();
        portfolioManager.accountManager().updateAccountList();
        Assert.assertNotNull(portfolioManager.accountManager().getAccount());
    }

    @Test(enabled = false)
    public void testUpdateCurrentAccount() throws RunnableException, NoAccountException {
        PortfolioManager portfolioManager = new PortfolioManager();
        portfolioManager.getPortfolio().setAccountName("DU0000001");

        IBWrapper.port = 4002;
        IBWrapper.mainWrapper().connect(101);

        portfolioManager.accountManager().accountUpdateTimeout = 20*1000;// TODO create setter & restore
        portfolioManager.accountManager().updateCurrentAccount();
        Assert.assertTrue(portfolioManager.accountManager().isAccountComplete(), "isAccountComplete");
        System.out.println(portfolioManager.getPortfolio().jsonStocks());

        IBWrapper.mainWrapper().disconnect();
    }

    public void testUniqueOrderUpdates() throws URISyntaxException, IOException {
        OrderStatusController controller = new OrderStatusController();
        OrderUpdate[] updates;
        updates = PortfolioUtils.loadJsonFromFile(PortfolioUtils.resourcePath("OrderUpdates.json"), OrderUpdate[].class);
        for (OrderUpdate update : updates) {
            controller.addOrderUpdate(update);
        }
        System.out.println("updates = " + controller.logAllOrderUpdates());

        System.out.println("updates.length = " + updates.length);
        System.out.println("controller = " + controller.getOrderUpdates().size());
        Assert.assertEquals(controller.getOrderUpdates().size(), 15);
    }
}
