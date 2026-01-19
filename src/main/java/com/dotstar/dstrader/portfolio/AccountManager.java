package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.TickType;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import com.ib.client.Contract;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

public class AccountManager {
    static Logger log = LogManager.getLogger("AccountManager");

    private List<String> accountsList = new ArrayList<>();
    private Portfolio portfolio;
    private boolean accountComplete;
    private transient String accountUpdateTime;
    private int accountTimeUpdates;
    public int accountUpdateTimeout = 2*60*1000;
    public int accountListTimeout = 2*60*1000;
    private String zoneId = "America/Los_Angeles";
    private IBWrapper ibWrapper;

    public AccountManager(IBWrapper ibWrapper, Portfolio portfolio) {
        this.ibWrapper = ibWrapper;
        setPortfolio(portfolio);
    }

    public void updateCurrentAccount() throws RunnableException {
        if (!accountsList.contains(portfolio.getAccountName())) {
            throw new IncompleteAccountException("Account " + portfolio.getAccountName() + " not in list " + accountsList);
        }
        int retries = 3;
        while (retries > 0) {
            try {
                _updateCurrentAccount(true);
                retries = 0;
            } catch (RunnableException e) {
                retries--;
                if (retries <= 0) {
                    throw new RunnableException("updateCurrentAccount failed multiple times", e);
                } else {
                    log.warn(e.getMessage() + ": WILL RETRY");
                }
            }
        }
    }

    public void _updateCurrentAccount(boolean topLevel) throws RunnableException {
        log.info("Requesting account update");
        accountComplete = false;
        BooleanSupplier cond = this::isAccountComplete;
        RunnableWithException start = () -> {startUpdateCurrentAccount(portfolio.getAccountName());};
        PortfolioUtils.waitAndRetry(ibWrapper, cond, start, accountUpdateTimeout);

        if (!isAccountComplete()) {
            if (topLevel) {
                RunReport.loggedError("Account update incomplete");
            } else {
                RunReport.error("Account update incomplete");
            }
            log.debug(portfolio.jsonStocks());
            throw new IncompleteAccountException("Account update incomplete");
        } else if (topLevel) {
            RunReport.info("Account " + getAccount() +  " updated");
        }
        portfolio.updateTotalMarketValue();
        if (topLevel) {
            portfolio.validateCompleteness();
        }
    }

    public String getAccount() {
        return portfolio.getAccountName();
    }
    public boolean isAccountComplete() {
        return accountComplete;
    }

    public synchronized void updateAccountValue(String key, String value, String currency, String accountName) {
        if (!validateAccount(accountName)) {
            log.debug(">> Skip account " + accountName);
            return;
        }

        if (currency != null && !currency.equals("USD") && !currency.equals("BASE")) {
            log.error("Invalid currency " + currency);
        }

        log.trace("UpdateAccountValue. Key: " + key + ", Value: " + value + ", Currency: " + currency +
                ", AccountName: " + accountName + " ac "+ isAccountComplete());
        if (currency != null && currency.equals("USD")) {
            if (portfolio.getAccountName().equals(accountName)) {
                switch (key) {
                    //TODO VALIDATE THIS IS THE FIELD THAT REPRESENTS MONEY AVAILABLE (SETTLED)
                    case "CashBalance" -> {
                        portfolio.setCashValue(Double.parseDouble(value));
                        log.debug("Cash is " + portfolio.getCashValue());
                    }
                    case "NetLiquidation" -> portfolio.setNetLiquidation(Double.parseDouble(value));
                    case "GrossPositionValue" -> portfolio.setGrossPositionValue(Double.parseDouble(value));
                }
            }
        }
    }

    public synchronized void updatePortfolio(Contract contract, double position, double marketPrice, double marketValue,
                                             double averageCost, double unrealizedPNL, double realizedPNL, String accountName)
            throws MissingSymbolException, ConfigurationException, CannotCreateStockInfo {
        if (!validateAccount(accountName)) {
            log.debug(">> Skip account " + accountName);
            return;
        }

        // Use symbol + secType to distinguish instruments with same symbol but different types
        // (e.g., BTC crypto on PAXOS vs BTC Grayscale ETF stock)
        StockInfo stockInfo = portfolio.getStockInfoBySymbolAndType(contract.symbol(), contract.secType());
        if (stockInfo != null) {
            // stockInfo.setContract(contract);
            // TODO: Do not update contract as removes exchange...
            stockInfo.setPosition(position);
            stockInfo.setPrice(marketPrice);
            stockInfo.setPriceType(TickType.LAST_PRICE);
        } else  {
            portfolio.addStock(stockInfo = StockInfo.builder()
                            .symbol(contract.symbol())
                            .type(contract.secType())
                            .position(position == 0? marketValue/marketPrice : position)
                            // TODO SKETCHY depending on conn TWS truncates small values
                            .price(marketPrice)
                            .priceType(TickType.LAST_PRICE)
                            .build());
            stockInfo.afterLoad(false);
        }
    }

    private boolean validateAccount(String accountName) {
        if (accountName.equals(portfolio.getAccountName())) {
            return true;
        }
        RunReport.loggedError(new ConfigurationException(
                "Unexpected current account name " + accountName + ", expected " + portfolio.getAccountName()));
        return false;
    }


    public void startUpdateCurrentAccount(String accountName) {
        log.trace("AccountManager.startUpdateCurrentAccount " + "accountName = " + accountName);
        if (portfolio.getAccountName() == null) {
            log.debug("startUpdateCurrentAccount Missing account");
            return;
        }
        log.trace("reqAccountUpdates(false, accountName)");
        ibWrapper.mainClient().reqAccountUpdates(false, accountName); // stop previous
        log.trace("reqAccountUpdates(true, accountName)");
        ibWrapper.mainClient().reqAccountUpdates(true, accountName);
        accountComplete = false;
        accountUpdateTime = null;
        int maxAccountTimeUpdates = 5;
        accountTimeUpdates = maxAccountTimeUpdates;
        log.trace("end AccountManager.startUpdateCurrentAccount " + "accountName = " + accountName);
    }

    public void stopUpdateCurrentAccount(String accountName) {
        ibWrapper.mainClient().reqAccountUpdates(false, accountName);
    }

    public void accountDownloadEnd(String accountName) {
        log.debug("Account download finished: " + accountName + " (" + accountUpdateTime + ") [" + this + "]");
        accountComplete = true;
    }

    public void updateAccountTime(String timeStamp) {
        log.debug("Account time: " + timeStamp);
        // TODO Test accountUpdateFirst
        // Download end message is unreliable, so lets give up in after a few timeStamps
        if (accountUpdateTime == null || !accountUpdateTime.equals(timeStamp)) {
            accountTimeUpdates--;
        }
        accountUpdateTime = timeStamp;
        // Increased the max to avoid early end
        if (accountTimeUpdates == 0) {
            accountComplete = true;
            stopUpdateCurrentAccount(portfolio.getAccountName());
        }
    }

    public synchronized void managedAccounts(String accountsList) {
        log.debug("ManagedAccounts " + accountsList);
        List<String> list = Arrays.asList(accountsList.split(",", -1));
        this.accountsList = list;
    }

    public void updateAccountList() throws RunnableException, NoAccountException {
        if (accountsList.size() > 0) {
            return;
        }
        PortfolioUtils.waitAndRetry(
                ibWrapper, () -> (accountsList.size() > 0),
                () -> {
                    ibWrapper.mainClient().reqManagedAccts();},
                accountListTimeout);
        if (accountsList.size() == 0) {
            RunReport.loggedError("No accounts found");
            throw new NoAccountException("updateAccountList");
        } else {
            RunReport.info("Account list updated");
        }
    }

    // Test
    public void updateCurrentAccountAt(LocalTime when) throws RunnableException {
        RunnableWithException func = () -> {
            try {
                Thread.sleep(60*1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            _updateCurrentAccount(false);
        };
        RunnableWithException finalFunc = () -> {
            if (isAccountComplete()) {
                RunReport.info("Account " + getAccount() + " updated");
            }
            portfolio.validateCompleteness();
        };
        runFuncAt(when, func, finalFunc);
    }

    public void runFuncAt(LocalTime when, RunnableWithException func, RunnableWithException finalFunc) throws RunnableException {
        log.debug("Sleep until " + when.format(PortfolioUtils.timeSecFormatter)+ " to get updated account info");

        ZoneId zone = ZoneId.of("America/New_York");
        ZoneId here = ZoneId.systemDefault();

        ZonedDateTime end = LocalDateTime.of(LocalDate.now(), when).atZone(here);
        log.debug("updateCurrentAccountAt when " + end.format(PortfolioUtils.dateTimeDashFormatter));
        ZonedDateTime snapshotTime = null;

        while (snapshotTime == null || end.isAfter(snapshotTime)) {
            log.debug("updateCurrentAccountAt retry");
            try {
                func.runEx();
            } catch (RunnableException e) {
                snapshotTime = getSnapshotTime(accountUpdateTime);
                if (end.isAfter(snapshotTime)) {
                    throw e;
                }
            }
            snapshotTime = getSnapshotTime(accountUpdateTime);
            log.debug("updateCurrentAccountAt " + accountUpdateTime + " "
                    + snapshotTime.format(PortfolioUtils.dateTimeDashFormatter)
                    + " until " + end.format(PortfolioUtils.dateTimeDashFormatter)
                    + " isAfter? " + end.isAfter(snapshotTime));
        }
        finalFunc.runEx();
    }

    // 11:50
    private ZonedDateTime getSnapshotTime(String timeString) {
        ZoneId zone = ZoneId.of(zoneId); // Matches jts.ini
        ZoneId here = ZoneId.systemDefault();
        log.debug("Convert from " + zone.getId() + " to " + here.getId());
        return LocalDateTime.of(LocalDate.now(),
                LocalTime.from(PortfolioUtils.timeFormatter.parse(timeString)))
                .atZone(zone).withZoneSameInstant(here);
    }

    public String getZoneId() {
        return zoneId;
    }

    public void setZoneId(String zoneId) {
        this.zoneId = zoneId;
    }

    public void setPortfolio(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public List<String> getAccountList() {
        return accountsList;
    }
}
