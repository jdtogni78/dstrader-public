package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.AccountManager;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.NoAccountException;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.OrderUpdate;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicReference;

@Test
public class TestAccountManager {

    @Test(enabled = false)
    public void testUpdateAccountList() throws RunnableException, NoAccountException {
        IBWrapper ib = new IBWrapper();
        PortfolioManager portfolioManager = ib.getPortfolioManager();
        portfolioManager.getAccountManager().accountListTimeout = 2*1000; // TODO create setter & restore
        ib.reconnect();
        portfolioManager.getAccountManager().updateAccountList();
        Assert.assertNotNull(portfolioManager.getAccountManager().getAccount());
    }

    @DataProvider(name="multiRuns")
    public Object[][] dpMultiRuns() {
        return new Object[][]{{1},{2},{3},{4},{5},{1},{2},{3},{4},{5},{1},{2},{3},{4},{5}};
    }

    @Test(dataProvider = "multiRuns")
    public void testUpdateCurrentAccount(int test) throws RunnableException, NoAccountException {
        IBWrapper ibWrapper = new IBWrapper();
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.getPortfolio().setAccountName("DU0000001");
//        portfolioManager.getPortfolio().setAccountName("U0000005");
//        ibWrapper.port = IBWrapper.tws_live_port;
        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Is connected");

        portfolioManager.getAccountManager().accountUpdateTimeout = 20*1000;// TODO create setter & restore
        portfolioManager.getAccountManager().managedAccounts("DU0000001"); // fake account list update
        portfolioManager.getAccountManager().updateCurrentAccount();
        portfolioManager.getPortfolio().reportValue();
        Assert.assertTrue(portfolioManager.getAccountManager().isAccountComplete(), "isAccountComplete");
        System.out.println(portfolioManager.getPortfolio().jsonStocks());

        ibWrapper.disconnect();
    }

    public void testUpdateCurrentAccountRetries() throws RunnableException {
        IBWrapper ibWrapper = new IBWrapper();
        // Set invalid port and short timeout to ensure quick failure
        ibWrapper.port = 19999;
        ibWrapper.setPatientConnectTimeout(1000); // 1 second max for connection attempts
        PortfolioManager portfolioManager = ibWrapper.getPortfolioManager();
        portfolioManager.getPortfolio().setAccountName("DU0000001");
        portfolioManager.getAccountManager().managedAccounts("DU0000001");

        RunnableException re = null;
        try {
            portfolioManager.getAccountManager().accountUpdateTimeout = 100;// Short timeout
            portfolioManager.getAccountManager().updateCurrentAccount();
        } catch (RunnableException e) {
            re = e;
        }
        Assert.assertNotNull(re, "Expected RunnableException when account update fails multiple times");
        Assert.assertTrue(re.getMessage().contains("failed") || re.getMessage().contains("incomplete"),
                "Expected failure message, got: " + re.getMessage());
    }
}
