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
import java.util.function.BooleanSupplier;

public class AccountManager {
    static Logger log = LogManager.getLogger("AccountManager");

    private String accountsList;
    private String account;
    private Portfolio portfolio;
    private boolean accountComplete;
    private transient String accountUpdateTime;
    private int accountTimeUpdates;
    private final int maxAccountTimeUpdates = 2;
    public int accountUpdateTimeout = 6*60*1000;
    public int accountListTimeout = 6*60*1000;

    public AccountManager(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void updateCurrentAccount() throws RunnableException {
        _updateCurrentAccount(true);
    }

    public void _updateCurrentAccount(boolean topLevel) throws RunnableException {
        log.info("Requesting account update");
        accountComplete = false;
        BooleanSupplier cond = () -> (isAccountComplete());
        RunnableWithException start = () -> {startUpdateCurrentAccount();};
        PortfolioUtils.waitAndRetry(cond, start, accountUpdateTimeout);

        if (!isAccountComplete()) {
            if (topLevel) {
                RunReport.runError("Account update incomplete");
            } else {
                RunReport.log.error("Account update incomplete");
            }
            log.debug(portfolio.jsonStocks());
            throw new IncompleteAccountException("Account update incomplete");
        } else if (topLevel) {
            RunReport.log.info("Account " + getAccount() +  " updated");
        }
        portfolio.updateTotalMarketValue();
        if (topLevel) {
            portfolio.validateCompleteness();
        }
    }

    public String getAccount() {
        return account;
    }
    public boolean isAccountComplete() {
        return accountComplete;
    }

    public synchronized void updateAccountValue(String key, String value, String currency, String accountName) {
        validateAccount(accountName);
        if (currency != null && !currency.equals("USD") && !currency.equals("BASE")) {
            log.error("Invalid currency %s%n", currency);
        }

        log.trace("UpdateAccountValue. Key: " + key + ", Value: " + value + ", Currency: " + currency +
                ", AccountName: " + accountName + " ac "+ isAccountComplete());
        if (currency != null && currency.equals("USD")) {
            if (accountName.equals(accountName)) {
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
                                             double averageCost, double unrealizedPNL, double realizedPNL, String accountName) {
        log.debug("UpdatePortfolio. "+PortfolioUtils.contractString(contract)
                +": Position: "+position+", MarketPrice: "+marketPrice+", MarketValue: "+marketValue+", AverageCost: "+averageCost
                +", UnrealizedPNL: "+unrealizedPNL+", RealizedPNL: "+realizedPNL+", AccountName: "+accountName);

        validateAccount(accountName);

        StockInfo stockInfo = portfolio.getStockInfoBySymbol(contract.symbol());
        if (stockInfo != null) {
            // stockInfo.setContract(contract);
            // TODO: Do not update contract as removes exchange...
            stockInfo.setPosition(position);
            stockInfo.setPrice(marketPrice);
            stockInfo.setPriceType(TickType.LAST_PRICE);
        } else  {
            portfolio.add(stockInfo = StockInfo.builder()
                    .symbol(contract.symbol())
                    .type(contract.secType())
                    .position(position == 0? marketValue/marketPrice : position) // TODO SKETCHY depending on conn TWS truncates small values
                    .price(marketPrice)
                    .priceType(TickType.LAST_PRICE)
                    .build());
            try {
                stockInfo.afterLoad();
            } catch (CannotCreateStockInfo e) {
                e.printStackTrace();
            }
        }
    }

    private void validateAccount(String accountName) {
        if (!accountName.equals(account)) {
            RunReport.runError(new ConfigurationException("Unexpected account name " + accountName + ", expected " + account));
            IBWrapper.mainWrapper().disconnect();
        }
    }


    public void startUpdateCurrentAccount() {
        if (account == null) {
            log.debug("startUpdateCurrentAccount Missing account");
            return;
        }
        IBWrapper.mainClient().reqAccountUpdates(false, account); // stop previous
        IBWrapper.mainClient().reqAccountUpdates(true, account);
        accountComplete = false;
        accountUpdateTime = null;
        accountTimeUpdates = maxAccountTimeUpdates;
    }

    public void stopUpdateCurrentAccount() {
        IBWrapper.mainClient().reqAccountUpdates(false, account);
    }

    public void accountDownloadEnd(String accountName) {
        log.debug("Account download finished: " + accountName + " (" + accountUpdateTime + ")");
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
        if (accountTimeUpdates == 0) {
            accountComplete = true;
            stopUpdateCurrentAccount();
        }
    }

    public synchronized void managedAccounts(String accountsList) {
        log.debug("ManagedAccounts " + accountsList);
        this.accountsList = accountsList;
        log.debug("Ignoring account list");
        this.account = accountsList;
    }

    public void updateAccountList() throws RunnableException, NoAccountException {
        if (accountsList != null) {
            return;
        }
        account=null;
        PortfolioUtils.waitAndRetry(
                () -> (getAccount() != null),
                () -> {IBWrapper.mainClient().reqManagedAccts();},
                accountListTimeout);
        if (getAccount()==null) {
            RunReport.runError("No accounts found");
            throw new NoAccountException("updateAccountList");
        } else {
            RunReport.log.info("Account list updated");
        }
    }

    // Test
    public void updateCurrentAccountAt(LocalTime when) throws RunnableException {
        RunnableWithException func = () -> {
            _updateCurrentAccount(false);
            try {
                Thread.sleep(10*1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        };
        RunnableWithException finalFunc = () -> {
            if (isAccountComplete()) {
                RunReport.log.info("Account " + getAccount() + " updated");
            }
            portfolio.validateCompleteness();
        };
        runFuncAt(when, func, finalFunc);
    }

    public void runFuncAt(LocalTime when, RunnableWithException func, RunnableWithException finalFunc) throws RunnableException {
        log.debug("Sleep until " + when.format(PortfolioUtils.timeFormatter)+ " to get updated account info");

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
                    + " until " + end.format(PortfolioUtils.dateTimeDashFormatter));
        }
        finalFunc.runEx();
    }

    // 11:50
    private ZonedDateTime getSnapshotTime(String timeString) {
        ZoneId zone = ZoneId.of("America/New_York"); // Matches jts.ini
        ZoneId here = ZoneId.systemDefault();
        log.debug("Convert from " + zone.getId() + " to " + here.getId());
        return LocalDateTime.of(LocalDate.now(),
                LocalTime.from(PortfolioUtils.timeFormatter.parse(timeString)))
                .atZone(zone).withZoneSameInstant(here);
    }
}
