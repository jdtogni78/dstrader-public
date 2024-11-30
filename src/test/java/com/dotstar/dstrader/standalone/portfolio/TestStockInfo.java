package com.dotstar.dstrader.standalone.portfolio;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.model.TickType;
import com.dotstar.dstrader.portfolio.orders.SimpleRebalanceStrategy;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.standalone.TestUtils;
import com.ib.client.Decimal;
import com.ib.client.Order;
import com.ib.client.Types;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.ib.client.Contract;

@Test
public class TestStockInfo {
    @DataProvider(name="needsRebalance")
    public Object[][] dpNeedsRebalance() {
        return new Object[][]{
                //symb,  price, pos, tgt%, devi,  total, rebalance
                {"SOXL", 100.0, 1.0, 0.10, 0.01, 1000.0, false},
                {"SOXL", 110.0, 1.0, 0.10, 0.01, 1000.0, false},
                {"SOXL", 111.0, 1.0, 0.10, 0.01, 1000.0, true},
                {"SOXL",  90.0, 1.0, 0.10, 0.01, 1000.0, false},
                {"SOXL",  89.0, 1.0, 0.10, 0.01, 1000.0, true},
                // Change scale
                {"SPXL", 300.0, 1.0, 0.30, 0.03, 1000.0, false},
                {"SPXL", 330.0, 1.0, 0.30, 0.03, 1000.0, false},
                {"SPXL", 333.0, 1.0, 0.30, 0.03, 1000.0, true},
                {"SPXL", 270.0, 1.0, 0.30, 0.03, 1000.0, false},
                {"SPXL", 269.0, 1.0, 0.30, 0.03, 1000.0, true},
        };
    }

    @Test(dataProvider = "needsRebalance")
    public void testNeedsRebalance(String symbol, double price, double position, double targetShare, double deviation,
                                   double totalMarketValue, boolean expected) throws MissingSymbolException {
        Portfolio p = new Portfolio();
        p.setCashValue(totalMarketValue - (position*price));
        StockInfo stockInfo = StockInfo.builder()
                .symbol(symbol)
                .targetShare(targetShare)
                .deviationTrigger(deviation)
                .price(price)
                .position(position)
                .build();
        p.addStock(stockInfo);
        p.updateTotalMarketValue();
        boolean actual = stockInfo.needsRebalance();
        Assert.assertEquals(actual, expected, PortfolioUtils.jsonString(stockInfo) + " with total " + totalMarketValue);
    }

    @DataProvider(name="rebalancePlan")
    public Object[][] dpRebalancePlan() {
        return new Object[][]{
                //symb, mktval, tgt%, price, total,  action,  qty
                {"SOXL", 100.0, 0.10,  50.0, 1000.0, "NA",     0},
                {"SOXL", 125.0, 0.10,  50.0, 1000.0, "NA",     0},
                {"SOXL", 126.0, 0.10,  50.0, 1000.0, "SELL",   1},
                {"SOXL", 175.0, 0.10,  50.0, 1000.0, "SELL",   1},
                {"SOXL", 176.0, 0.10,  50.0, 1000.0, "SELL",   2},
                // BUY
                {"SOXL",   0.0, 0.10,  50.0, 1000.0, "BUY",    2},
                {"SOXL",   1.0, 0.10,  50.0, 1000.0, "BUY",    1},
                {"SOXL",  25.0, 0.10,  50.0, 1000.0, "BUY",    1},
                {"SOXL",  26.0, 0.10,  50.0, 1000.0, "BUY",    1},
                {"SOXL",  50.0, 0.10,  50.0, 1000.0, "BUY",    1},
                {"SOXL",  51.0, 0.10,  50.0, 1000.0, "NA",     0},
                {"SOXL",  75.0, 0.10,  50.0, 1000.0, "NA",     0}, // old threashold
                {"SOXL",  76.0, 0.10,  50.0, 1000.0, "NA",     0},
                // extreme
                {"SOXL",   0.0, 0.20,  10.0, 100000.0, "BUY", 2000},
                {"SOXL", 100.0,  0.0, 100.0,  100.0, "SELL",   1}, // sell all
                // validate
                {"SOXL",   0.0,  1.0,  101.0,   100.0,  "NA",    0}, // max single order rounding error, now no order
                {"SOXL",   0.0,  1.0,  100.1,   100.0,  "NA",    0}, // max single order rounding error, now no order
                {"SOXL",   0.0,  1.0,  100.01,  100.0,  "NA",    0}, // max single order rounding error, now no order
                {"SOXL",   0.0,  1.0,  100.001, 100.0,  "NA",    0}, // max single order rounding error, now no order
        };
    }
// TODO               {"SOXL",  50.0,  1.0,  50.0,   99.0, "BUY",    1}, // insufficient cash

    @Test(dataProvider = "rebalancePlan")
    public void testRebalancePlan(String symbol, double marketValue,
                                  double targetShare, double price, double totalMarketValue,
                                  String action, double quantity) throws UnsupportedOrderActionException, InvalidOrderSizeException, MissingSymbolException {
        _rebalancePlan(symbol, "STK", marketValue, targetShare, price, totalMarketValue, action, quantity, false);
    }

    @DataProvider(name="rebalancePlanNonStock")
    public Object[][] dpRebalancePlanNonStock() {
        return new Object[][]{
                //symb, type,    mktval, tgt%,    price, total,  action,  qty
                {"BTC", "CRYPTO", 176.0, 0.10,  10000.0, 1000.0, "SELL",   0.0076, true},
                {"BTC", "CRYPTO",   0.0, 0.10,  10000.0, 1000.0, "BUY",    0.01  , true},
                {"FFF", "FUND",   176.0, 0.10,  10000.0, 1000.0, "SELL",   0.0076, true},
                {"FFF", "FUND",     0.0, 0.10,  10000.0, 1000.0, "BUY",    0.01  , true},

                {"BTC", "CRYPTO", 100.0, 0.10,  10000.0, 1000.0, "NA",     0.0   , false},
                {"BTC", "CRYPTO", 125.1, 0.10,  10000.0, 1000.0, "SELL",   0.00251,false},
                {"BTC", "CRYPTO", 125.0, 0.10,  10000.0, 1000.0, "NA",     0.0   , false},
                {"BTC", "CRYPTO",  75.0, 0.10,  10000.0, 1000.0, "NA",     0.0   , false},
                {"BTC", "CRYPTO",  74.8, 0.10,  10000.0, 1000.0, "BUY",    0.0026, false},

                {"FFF", "FUND",   100.0, 0.10,  10000.0, 1000.0, "NA",     0.0   , false},
                {"FFF", "FUND",   125.1, 0.10,  10000.0, 1000.0, "SELL",   0.00251,false},
                {"FFF", "FUND",   125.0, 0.10,  10000.0, 1000.0, "NA",     0.0   , false},
                {"FFF", "FUND",    75.0, 0.10,  10000.0, 1000.0, "NA",     0.0   , false},
                {"FFF", "FUND",    74.8, 0.10,  10000.0, 1000.0, "BUY",    0.0026, false},
        };
    }
    @Test(dataProvider = "rebalancePlanNonStock")
    public void testRebalancePlanNonStock(String symbol, String type, double marketValue,
                                          double targetShare, double price, double totalMarketValue,
                                          String action, double quantity, boolean dueByDate) throws UnsupportedOrderActionException, InvalidOrderSizeException, MissingSymbolException {
        _rebalancePlan(symbol, type, marketValue, targetShare, price, totalMarketValue, action, quantity, dueByDate);
    }

    private void _rebalancePlan(String symbol, String type, double marketValue,
                                double targetShare, double price, double totalMarketValue,
                                String action, double quantity, boolean dueByDate) throws UnsupportedOrderActionException, InvalidOrderSizeException, MissingSymbolException {
        StockInfo stockInfo = StockInfo.builder()
                .symbol(symbol)
                .type(Types.SecType.valueOf(type))
                .targetShare(targetShare)
                .deviationTrigger(targetShare / 2.0)
                .price(price)
                .position(marketValue / price)
                .build();

        Portfolio portfolio = new Portfolio();
        portfolio.setMaxSingleOrder(1.0);
        portfolio.setCashValue(totalMarketValue - marketValue);
        stockInfo.setPortfolio(portfolio);
        portfolio.addStock(stockInfo);
        portfolio.updateTotalMarketValue();

        double availableCash = portfolio.getCashAvailableForTrades();
        Order order = SimpleRebalanceStrategy.rebalance(stockInfo, totalMarketValue, dueByDate, availableCash);
        if (quantity == 0) {
            Assert.assertNull(order);
            return;
        }
        assert order != null;
        Assert.assertEquals(order.action().name(), action);

        double change = Math.floor(Math.abs(totalMarketValue * targetShare - marketValue)*100.00)/100.00;
        if (stockInfo.getType() == Types.SecType.CRYPTO) {
            if (order.action() == Types.Action.BUY) {
                Assert.assertEquals(order.cashQty(), change);
            } else {
                Assert.assertEquals(order.totalQuantity(), Decimal.get(quantity));
            }
        } else if (stockInfo.getType() == Types.SecType.FUND) {
            if (order.action() == Types.Action.BUY) {
                Assert.assertEquals(order.cashQty(), change);
            } else {
                // ERR-ID 2, 10207, For funds non-zero Order Size cannot contain more than 3 decimals.
                Assert.assertEquals(order.totalQuantity(), Decimal.get(Math.floor(quantity*1000.0)/1000.0));
            }
        } else {
            Assert.assertEquals(order.totalQuantity(), Decimal.get(quantity));
        }

        // test validate order
        StockOrder stockOrder = new StockOrder(stockInfo, order);
        stockOrder.validateOrder();
    }

    @DataProvider(name="priceChange")
    public Object[][] dpPriceChange() {
        return new Object[][]{
                //type1, type2, change?
                {TickType.LAST_PRICE,           TickType.LAST_PRICE,            true},
                {TickType.DELAYED_LAST_PRICE,   TickType.LAST_PRICE,            true},
                {TickType.CLOSE_PRICE,          TickType.LAST_PRICE,            true},
                {TickType.DELAYED_CLOSE_PRICE,  TickType.LAST_PRICE,            true},

                {TickType.LAST_PRICE,           TickType.DELAYED_LAST_PRICE,    false},
                {TickType.DELAYED_LAST_PRICE,   TickType.DELAYED_LAST_PRICE,    true},
                {TickType.CLOSE_PRICE,          TickType.DELAYED_LAST_PRICE,    true},
                {TickType.DELAYED_CLOSE_PRICE,  TickType.DELAYED_LAST_PRICE,    true},

                {TickType.LAST_PRICE,           TickType.CLOSE_PRICE,           false},
                {TickType.DELAYED_LAST_PRICE,   TickType.CLOSE_PRICE,           false},
                {TickType.CLOSE_PRICE,          TickType.CLOSE_PRICE,           true},
                {TickType.DELAYED_CLOSE_PRICE,  TickType.CLOSE_PRICE,           true},

                {TickType.LAST_PRICE,           TickType.DELAYED_CLOSE_PRICE,   false},
                {TickType.DELAYED_LAST_PRICE,   TickType.DELAYED_CLOSE_PRICE,   false},
                {TickType.CLOSE_PRICE,          TickType.DELAYED_CLOSE_PRICE,   false},
                {TickType.DELAYED_CLOSE_PRICE,  TickType.DELAYED_CLOSE_PRICE,   true},
        };
    }

    @Test(dataProvider = "priceChange")
    public void testPriceChange(TickType from, TickType to, boolean change) {
        StockInfo stockInfo = StockInfo.builder()
                .symbol("IAU")
                .price(1)
                .priceType(from)
                .build();
        Assert.assertEquals(stockInfo.getPrice(), 1);
        stockInfo.setPrice(2, to);
        Assert.assertEquals(stockInfo.getPrice(), change?2:1);
    }

    public void testMultiplier() throws MissingSymbolException {
        StockInfo stockInfo = StockInfo.builder()
                .symbol("IAU")
                .price(10)
                .position(100)
                .build();
        Assert.assertEquals(stockInfo.getMarketValue(), 1000);

        stockInfo.report();

        Portfolio portfolio = new Portfolio();
        portfolio.addStock(stockInfo);
        portfolio.startSimulation();
        stockInfo.setMultiplier(3);
        stockInfo.resetPrice();
        stockInfo.setPrice(11);
        stockInfo.adjustMultiplier();
        Assert.assertEquals(stockInfo.getPosition(), 1300.0/11.0);
    }

    @Test(expectedExceptions = CannotCreateStockInfo.class)
    public void testNoType() throws CannotCreateStockInfo, ConfigurationException {
        StockInfo stockInfo = StockInfo.builder()
                .symbol("IAU")
                .build();
        stockInfo.afterLoad(false);
    }

    public void testFundVSStockOrderCalculation() throws CannotCreateStockInfo, MissingSymbolException, ConfigurationException {
        PortfolioManager portfolioManager = new PortfolioManager(new IBWrapper());
        StockInfo stock = TestUtils.createStockInfo(portfolioManager, "SOXL", "STK");
        double price = 10.0;
        stock.setPrice(price);
        double targetShare = 0.100005; // allows testing rounding
        stock.setTargetShare(targetShare);

        double totalMarketValue = 1000.0;
        boolean dueByDate = false;
        Portfolio port = portfolioManager.getPortfolio();
        port.setCashValue(totalMarketValue);
        double availableCash = port.getCashAvailableForTrades();
        Order os = SimpleRebalanceStrategy.rebalance(stock, totalMarketValue, dueByDate, availableCash);
        StockOrder sos = new StockOrder(stock, os);

        Assert.assertEquals(sos.getCost(), 100.0);
        Assert.assertEquals(sos.getQuantity(), price);

        StockInfo fund  = TestUtils.createStockInfo(portfolioManager, "FTBFX", "FUND");
        fund.setPrice(price);
        fund.setTargetShare(targetShare);
        Order of = SimpleRebalanceStrategy.rebalance(fund, totalMarketValue, dueByDate, availableCash);
        StockOrder sof = new StockOrder(fund, of);

        // cost & quantity are calculated differently
        Assert.assertEquals(sos.getCost(), sof.getCost());
        Assert.assertEquals(sos.getQuantity(), sof.getQuantity());
    }

    public void testStockInfo() throws CannotCreateStockInfo {
        StockInfo stockInfo = StockInfo.builder()
                .symbol("IAU")
                .type(Types.SecType.STK)
                .build();
        Contract contract = stockInfo.getContract();
        Assert.assertEquals(contract.symbol(), "IAU");
        Assert.assertEquals(contract.secType(), Types.SecType.STK);
        // so influence on price
        stockInfo.addPriceInfo(TickType.LAST_PRICE.ordinal(), 100.0);
        stockInfo.addPriceInfo(TickType.DELAYED_LAST_PRICE.ordinal(), 110.0);
        Assert.assertEquals(stockInfo.getPrice(), 0.0);
        stockInfo.setPrice(100.0, TickType.LAST_PRICE);
        Assert.assertEquals(stockInfo.getPrice(), 100.0);
        Assert.assertEquals(stockInfo.getPrice(TickType.DELAYED_LAST_PRICE.ordinal()), 110.0);
        stockInfo.setPrice(200.0);
        Assert.assertEquals(stockInfo.getPrice(), 200.0);
        stockInfo.setPriceType(TickType.DELAYED_LAST_PRICE);
        // no change...
        Assert.assertEquals(stockInfo.getPrice(), 200.0);
        int id = stockInfo.getId();
        int next = stockInfo.nextId();
        Assert.assertEquals(id, next-1);
    }
}
