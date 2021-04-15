package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import com.ib.client.Contract;
import org.apache.log4j.Logger;

import java.util.function.BooleanSupplier;

public class AccountManager {
    static Logger log = Logger.getLogger("AccountManager");

    private String accountsList;
    private String account;
    private Portfolio portfolio;
    private boolean accountComplete;

    public AccountManager(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public void updateCurrentAccount() throws Exception {
        accountComplete = false;
        BooleanSupplier cond = () -> (isAccountComplete());
        Runnable start = () -> {startUpdateCurrentAccount();};
        PortfolioUtils.waitAndRetry(cond, start);

        if (!isAccountComplete()) {
            log.debug(portfolio.jsonStocks());
            throw new Exception("updateCurrentAccount");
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
            System.out.printf("Invalid currency %s%n", currency);
        }

        log.debug("UpdateAccountValue. Key: " + key + ", Value: " + value + ", Currency: " + currency +
                ", AccountName: " + accountName + " ac "+ isAccountComplete());
        if (currency != null && currency.equals("USD")) {
            if (accountName.equals(accountName)) {
                switch (key) {
                    case "CashBalance":
                        portfolio.setCashValue(Double.parseDouble(value));
                        log.debug("Cash is " + portfolio.getCashValue());
                        break;
                }
            }
        }
    }

    public synchronized void updatePortfolio(Contract contract, double position, double marketPrice, double marketValue,
                                             double averageCost, double unrealizedPNL, double realizedPNL, String accountName) {
        log.debug("UpdatePortfolio. "+contract.symbol()+", "+contract.secType()+" @ "+contract.exchange()
                +": Position: "+position+", MarketPrice: "+marketPrice+", MarketValue: "+marketValue+", AverageCost: "+averageCost
                +", UnrealizedPNL: "+unrealizedPNL+", RealizedPNL: "+realizedPNL+", AccountName: "+accountName);

        validateAccount(accountName);

        StockInfo stockInfo = Portfolio.mainPortfolio().getStockInfoBySymbol(contract.symbol());
        if (stockInfo != null) {
            stockInfo.setContract(contract);
            stockInfo.setPosition(position);
            stockInfo.setPrice(marketPrice);
        } else  {
            portfolio.add(StockInfo.builder()
                    .contract(contract)
                    .symbol(contract.symbol())
                    .position(position)
                    .price(marketPrice)
                    .build());
        }
    }

    private void validateAccount(String accountName) {
        if (!accountName.equals(account)) {
            System.out.printf("Unexpected account name %s (expected %s)%n", accountName, account);
        }
    }


    public void startUpdateCurrentAccount() {
        if (account == null) {
            log.debug("startUpdateCurrentAccount Missing account");
            return;
        }
        SimpleWrapper.mainClient().reqAccountUpdates(true, account);
        accountComplete = false;
    }

    public void stopUpdateCurrentAccount() {
        SimpleWrapper.mainClient().reqAccountUpdates(false, account);
    }

    public void accountDownloadEnd(String accountName) {
        log.debug("Account download finished: "+accountName+"\n");
        accountComplete = true;
    }

    public synchronized void managedAccounts(String accountsList) {
        log.debug("ManagedAccounts " + accountsList);
        this.accountsList = accountsList;
        log.debug("Ignoring account list");
        this.account = accountsList;
    }

    public void updateAccountList() throws Exception {
        account=null;
        PortfolioUtils.waitAndRetry(() -> (getAccount() != null), () -> {SimpleWrapper.mainClient().reqManagedAccts();});
        if (getAccount()==null) {
            throw new Exception("updateAccountList");
        }
    }

}
