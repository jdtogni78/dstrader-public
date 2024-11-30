package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.AccountManager;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.OrderUpdate;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import com.ib.client.Contract;
import com.ib.client.EClient;
import org.mockito.Mock;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Test
public class TestAccountManager {
    @Mock IBWrapper ibWrapper = mock(IBWrapper.class);

    private int timeout = 5*1000;
    private PortfolioManager portfolioManager;
    private AccountManager accountManager;
    private String testAccount;

    @BeforeMethod
    public void setup() {
        EClient client = mock(EClient.class);
        when(ibWrapper.mainClient()).thenReturn(client);
        portfolioManager = new PortfolioManager(ibWrapper);
        accountManager = portfolioManager.getAccountManager();
        when(ibWrapper.getPortfolioManager()).thenReturn(portfolioManager);
        testAccount = "DU0000001";
        portfolioManager.getPortfolio().setAccountName(testAccount);
    }

    public void testRunAt() throws RunnableException {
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

    public void testUniqueOrderUpdates() throws URISyntaxException, IOException {
        OrderStatusController controller = new OrderStatusController(null);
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


    @Test
    public void testManagedAccounts() {
        accountManager.managedAccounts("ACC1,ACC2,ACC3");
        Assert.assertEquals(accountManager.getAccountList().size(), 3);
        Assert.assertTrue(accountManager.getAccountList().contains("ACC1"));
        Assert.assertTrue(accountManager.getAccountList().contains("ACC2"));
        Assert.assertTrue(accountManager.getAccountList().contains("ACC3"));
    }

    @Test
    public void testUpdateAccountValue() {
        // Test cash balance update
        accountManager.updateAccountValue("CashBalance", "1000.50", "USD", testAccount);
        Assert.assertEquals(portfolioManager.getPortfolio().getCashValue(), 1000.50);

        // Test net liquidation update
        accountManager.updateAccountValue("NetLiquidation", "5000.75", "USD", testAccount);
        Assert.assertEquals(portfolioManager.getPortfolio().getNetLiquidation(), 5000.75);

        // Test wrong account should not update values
        accountManager.updateAccountValue("CashBalance", "999.99", "USD", "WRONG_ACCOUNT");
        Assert.assertEquals(portfolioManager.getPortfolio().getCashValue(), 1000.50);
    }

    @Test
    public void testUpdatePortfolio() throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        Contract contract = new Contract();
        contract.symbol("AAPL");
        contract.secType("STK");

        accountManager.updatePortfolio(contract, 100, 150.0, 15000.0, 145.0, 500.0, 0.0, testAccount);

        StockInfo stock = portfolioManager.getPortfolio().getStockInfoBySymbol("AAPL");
        Assert.assertNotNull(stock);
        Assert.assertEquals(stock.getPosition(), 100.0);
        Assert.assertEquals(stock.getPrice(), 150.0);
    }

    @Test
    public void testUpdateAccountTime() {
        accountManager.startUpdateCurrentAccount(testAccount);

        // Should complete after receiving multiple timestamps
        accountManager.updateAccountTime("11:31:00");
        accountManager.updateAccountTime("11:32:00");
        accountManager.updateAccountTime("11:33:00");
        accountManager.updateAccountTime("11:34:00");
        Assert.assertFalse(accountManager.isAccountComplete());
        accountManager.updateAccountTime("11:35:00");
        Assert.assertTrue(accountManager.isAccountComplete());
    }
}
