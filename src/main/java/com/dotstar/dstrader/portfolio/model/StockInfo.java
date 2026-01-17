package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.exceptions.ConfigurationException;
import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Contract;
import com.ib.client.Types;
import lombok.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashMap;
import java.util.Map;

import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.currencyFormat;
import static com.dotstar.dstrader.portfolio.utils.PortfolioUtils.percentFormat;

@Getter
@Setter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class StockInfo {
    protected static final Logger log = LogManager.getLogger("StockInfo");

    private transient Contract contract;
    private transient Contract optionContract;
    protected transient Portfolio portfolio;

    private static int nextId = (int) Math.floor(Math.random()*10000.0);
    @Builder.Default
    private int id = nextId++;

    private String symbol;
    protected Types.SecType type;
    @Setter private double position;
    @Setter protected double price;
    private TickType priceType;

    protected double targetShare;
    private double deviationTrigger;

    @Builder.Default
    protected double multiplier = 1.0;

    @Builder.Default
    Map<Integer, Double> priceInfo = new HashMap<>();

    @Setter @Getter private transient String headTimestamp;
    private transient double oldPrice;

    public void setContract(Contract contract) {
        this.contract = contract;
        this.symbol = contract.symbol();
    }

    public int nextId() {
        id = nextId++;
        return id;
    }
    public void resetPrice() {
        if (price != 0) {
            oldPrice = price;
        }
        price = 0;
        priceType = null;
    }

    public void setPrice(double price, TickType priceType) {
        boolean change = false;
        if (this.priceType != null) {
            switch (this.priceType) {
                case DELAYED_CLOSE_PRICE:
                    change |= (priceType == TickType.DELAYED_CLOSE_PRICE);
                case CLOSE_PRICE:
                    change |= (priceType == TickType.CLOSE_PRICE);
                case DELAYED_LAST_PRICE:
                    change |= (priceType == TickType.DELAYED_LAST_PRICE);
                case LAST_PRICE:
                    change |= (priceType == TickType.LAST_PRICE);
            }
        } else {
            change = true;
        }
        // TODO: assuming there is always a price
        // was breaking as sequence of prices received was leading to a zero in the end
        if (change && price != 0) {
            this.priceType = priceType;
            setPrice(price);
        }
    }

    public boolean needsRebalance() {
        return this.needsRebalance(1.0);
    }
    public boolean needsRebalance(double percent) {
        if (portfolio == null) {
            return false;
        }
        double curShare = portfolio.getTotalMarketValue() == 0 ? 0 : getMarketValue()/portfolio.totalMarketValue;
        double trigger = deviationTrigger * percent;
        double low = targetShare - trigger;
        double high = targetShare + trigger;
        double err = 0.0001;
        boolean isLow  = curShare < low - err;
        boolean isHigh = curShare > high + err;
        log.debug(PortfolioUtils.jsonString(this));
        boolean ret = isHigh || isLow;
        if (ret) {
            log.info("needsRebalance " + symbol +
                    (portfolio != null?" cycleDay=" + portfolio.getRunState().cycleDay():"") +
                    " tMkt=" + portfolio.getTotalMarketValue() +
                    " mkt2=" + getMarketValue()/portfolio.totalMarketValue +
                    " cur=" + percentFormat.format(curShare) +
                    " low=" + percentFormat.format(low) + " isLow? " + isLow +
                    " high=" + percentFormat.format(high) + " isHigh? " + isHigh);
        }
        RunReport.info(symbol +
                " Value=" + currencyFormat.format(getMarketValue()) +
                " Share=" + percentFormat.format(curShare) +
                " (" + percentFormat.format(low) +
                " > " + percentFormat.format(targetShare) +
                " > " + percentFormat.format(high) + ")"
                + (ret? " Needs re-balance!":""));
        return ret;
    }

    public void afterLoad(boolean checkTarget) throws CannotCreateStockInfo, ConfigurationException {
        if (symbol == null || symbol.isEmpty() || symbol.length() < 3) {
            throw new ConfigurationException("Invalid symbol: " + symbol);
        }
        if (contract == null) {
            createContract();
        }
        if (checkTarget) {
            if (deviationTrigger < 0)
                throw new ConfigurationException("deviationTrigger cannot be negative (" + deviationTrigger + ")");
            if (targetShare < 0)
                throw new ConfigurationException("targetShare cannot be zero or negative (" + targetShare + ")");
            if (deviationTrigger > targetShare && !(deviationTrigger == 0 && targetShare == 0))
                throw new ConfigurationException("deviationTrigger (" + deviationTrigger + ") cannot be more than targetShare (" + targetShare + ")");
            if (deviationTrigger >= 0.9)
                throw new ConfigurationException("deviationTrigger cannot be more than 30% (" + deviationTrigger + ")");
        }
        if (priceInfo == null) {
            priceInfo = new HashMap<>();
        }
    }

    public void adjustMultiplier() {
        if (portfolio.isSimulation()) {
            if (oldPrice != 0 && price != 0 && multiplier != 1) {
                // lets say
                // marketValue=1000, qty=100, old price=10, mult=3
                // price=11, change=1, adjustedPrice=13
                // adjusted mv=1300, so position=1300/11
                // this way we dont need to mess w price
                double change = (price - oldPrice);
                double adjustedPrice = change * multiplier + oldPrice;
                double adjustedMarketValue = position * adjustedPrice;
                double adjustedPosition = adjustedMarketValue / price;
                setPosition(adjustedPosition);
            }
        }
    }

    public Contract getContract() throws CannotCreateStockInfo {
        if (contract == null) {
            createContract();
        }
        return contract;
    }

    private void createContract() throws CannotCreateStockInfo {
        if (type == null) {
            throw new CannotCreateStockInfo("Unknown type: " + type);
        }
        switch (type) {
            case STK -> StockContract(symbol);
            case FUND -> MutualFund(symbol);
            case CRYPTO -> CryptoContract(symbol);
            default -> throw new CannotCreateStockInfo("Unknown type: " + type);
        }
    }

    public Contract getOptionContract() throws CannotCreateStockInfo {
        if (optionContract == null) {
            createOptionContract();
        }
        return optionContract;
    }

    private void createOptionContract() throws CannotCreateStockInfo {
        if (type == null) {
            throw new CannotCreateStockInfo("Unknown type: " + type);
        }
        switch (type) {
            case STK -> StockOptionContract(symbol);
//            case FUND -> MutualFund(symbol);
//            case CRYPTO -> CryptoContract(symbol);
            default -> throw new CannotCreateStockInfo("Unknown type: " + type);
        }
    }

    private StockInfo StockOptionContract(String symbol) {
        StockContract(symbol);
        this.optionContract = this.contract;
        this.optionContract.secType(Types.SecType.OPT);
        this.optionContract.right(Types.Right.Call);
        return this;
    }

    private StockInfo CryptoContract(String symbol) {
        Contract contract = new Contract();
        contract.symbol(symbol);
        contract.secType(Types.SecType.CRYPTO);
        contract.currency("USD");
        contract.exchange("PAXOS"); // Fixed: Crypto must use PAXOS directly, not SMART routing
        // Note: primaryExch not needed for crypto - exchange is set directly
        this.setContract(contract);
        return this;
    }

    public StockInfo StockContract(String symbol) {
        Contract contract = new Contract();
        contract.symbol(symbol);
        contract.secType(Types.SecType.STK);
        contract.currency("USD");
        contract.exchange("SMART");
        contract.primaryExch("ARCA");
        this.setContract(contract);
        return this;
    }

    public StockInfo MutualFund(String symbol) {
        Contract contract = new Contract();
        contract.symbol(symbol);
        contract.secType(Types.SecType.FUND);
        contract.exchange("FUNDSERV");
        contract.currency("USD");
        this.setContract(contract);
        return this;
    }

    public double getCurrentShare() throws NoPortfolioException {
        if (portfolio == null) {
            throw new NoPortfolioException("Portfolio must be associated");
        }
        return portfolio.totalMarketValue == 0 ? 0 : getMarketValue() / portfolio.totalMarketValue;
    }

    public double getMarketValue() {
        return position * price;
    }

    public double getPriceOf(double totalQuantity) {
        return price * totalQuantity;
    }
    public double getQuantityFor(double cashQty) {
        return cashQty / price;
    }


    public void report() {
        StringBuilder stringBuilder = new StringBuilder(symbol)
                .append(" ").append(type)
                .append(" Pos=").append(position)
                .append(" Price=").append(currencyFormat.format(price))
                .append(" Market Value=").append(currencyFormat.format(getMarketValue()));
        try {
            stringBuilder
                    .append(" Share=").append(percentFormat.format(getCurrentShare()))
                    .append(" Target=").append(percentFormat.format(targetShare))
                    .append(" Dev=").append(percentFormat.format(deviationTrigger));
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (priceType != null && priceType != TickType.LAST_PRICE) {
            stringBuilder.append(" Price Type=").append(priceType);
        }
        if (multiplier != 1) {
            stringBuilder.append(" Mult=").append(multiplier).append("x");
        }
        RunReport.info(stringBuilder.toString());
    }

    public void reportCSV() {
        RunReport.info(symbol + "," + currencyFormat.format(getMarketValue()));
    }

    public void addPriceInfo(int field, double price) {
        priceInfo.put(field, price);
    }
    public double getPrice(int field) {
        return priceInfo.getOrDefault(field, 0.0);
    }

}
