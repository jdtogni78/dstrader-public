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
import java.util.concurrent.atomic.AtomicReference;

@Test
public class TestAccountManager {

    private int timeout = 5*1000;

    public void testRunAt() throws RunnableException {
        IBWrapper ib = new IBWrapper();
        AccountManager accountManager = new AccountManager(ib, null);
        accountManager.setZoneId("America/New_York");
        LocalTime now = LocalTime.of(10,0);
        int diffHours = 3; // depends on timezone set on TWS vs Local
        LocalTime twsTime = now.plusHours(diffHours);
        accountManager.updateAccountTime(twsTime.minusMinutes(1).format(PortfolioUtils.timeFormatter));

        // emulates zone & hour
        LocalTime when = now.plusMinutes(10);
        AtomicReference<LocalTime> time = new AtomicReference<>(twsTime);
        Assert.assertTrue(when.isAfter(time.get().minusHours(diffHours)));

        RunnableWithException func = () -> {
            Assert.assertTrue(when.isAfter(time.get().minusHours(diffHours)));
            time.set(time.get().plusMinutes(1));
            accountManager.updateAccountTime(time.get().format(PortfolioUtils.timeFormatter));
        };
        accountManager.runFuncAt(when, func, () -> {
            Assert.assertFalse(when.isAfter(time.get().minusHours(diffHours)));
        });
    }

    @Test(enabled = false)
    public void testUpdateAccountList() throws RunnableException, NoAccountException {
        IBWrapper ib = new IBWrapper();
        PortfolioManager portfolioManager = new PortfolioManager(ib);
        portfolioManager.accountManager().accountListTimeout = 2*1000; // TODO create setter & restore
        ib.reconnect();
        portfolioManager.accountManager().updateAccountList();
        Assert.assertNotNull(portfolioManager.accountManager().getAccount());
    }

    @Test(enabled = false)
    public void testUpdateCurrentAccount() throws RunnableException, NoAccountException {
        IBWrapper ib = new IBWrapper();
        PortfolioManager portfolioManager = new PortfolioManager(ib);
        portfolioManager.getPortfolio().setAccountName("DU0000001");

        ib.port = IBWrapper.ib_paper_port;
        ib.connect();

        portfolioManager.accountManager().accountUpdateTimeout = 20*1000;// TODO create setter & restore
        portfolioManager.accountManager().updateCurrentAccount();
        Assert.assertTrue(portfolioManager.accountManager().isAccountComplete(), "isAccountComplete");
        System.out.println(portfolioManager.getPortfolio().jsonStocks());

        ib.disconnect();
    }

    public void testUniqueOrderUpdates() throws URISyntaxException, IOException {
        IBWrapper ibWrapper = new IBWrapper();
        OrderStatusController controller = new OrderStatusController(ibWrapper);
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
