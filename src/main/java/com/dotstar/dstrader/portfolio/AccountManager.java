package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import com.ib.client.Contract;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public class AccountManager {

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
            System.out.println(portfolio.jsonStocks());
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

        System.out.println("UpdateAccountValue. Key: " + key + ", Value: " + value + ", Currency: " + currency +
                ", AccountName: " + accountName + " ac "+ isAccountComplete());
        if (currency != null && currency.equals("USD")) {
            if (accountName.equals(accountName)) {
                switch (key) {
                    case "CashBalance":
                        portfolio.setCashValue(Double.parseDouble(value));
                        System.out.println("Cash is " + portfolio.getCashValue());
                        break;
                }
            }
        }
    }

    public synchronized void updatePortfolio(Contract contract, double position, double marketPrice, double marketValue,
                                             double averageCost, double unrealizedPNL, double realizedPNL, String accountName) {
        System.out.println("UpdatePortfolio. "+contract.symbol()+", "+contract.secType()+" @ "+contract.exchange()
                +": Position: "+position+", MarketPrice: "+marketPrice+", MarketValue: "+marketValue+", AverageCost: "+averageCost
                +", UnrealizedPNL: "+unrealizedPNL+", RealizedPNL: "+realizedPNL+", AccountName: "+accountName);

        validateAccount(accountName);

        AtomicReference<StockInfo> found = new AtomicReference<>();
        Portfolio.mainPortfolio().getStocks().forEach(stockInfo -> {
            if (stockInfo.getContract().symbol().equals(contract.symbol())) {
                stockInfo.setContract(contract);
                stockInfo.setPosition(position);
                stockInfo.setPrice(marketPrice);
                stockInfo.setMarketValue(marketValue);
                found.set(stockInfo);
            }
        });

        if (found.get() == null) {
            portfolio.add(StockInfo.builder()
                    .contract(contract)
                    .symbol(contract.symbol())
                    .position(position)
                    .price(marketPrice)
                    .marketValue(marketValue)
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
            System.out.println("startUpdateCurrentAccount Missing account");
            return;
        }
        SimpleWrapper.mainClient().reqAccountUpdates(true, account);
        accountComplete = false;
    }

    public void stopUpdateCurrentAccount() {
        SimpleWrapper.mainClient().reqAccountUpdates(false, account);
    }

    public void accountDownloadEnd(String accountName) {
        System.out.println("Account download finished: "+accountName+"\n");
        accountComplete = true;
    }

    public synchronized void managedAccounts(String accountsList) {
        System.out.println("ManagedAccounts " + accountsList);
        this.accountsList = accountsList;
        System.out.println("Ignoring account list");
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
