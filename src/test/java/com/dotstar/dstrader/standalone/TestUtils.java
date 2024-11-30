package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.*;
import com.dotstar.dstrader.portfolio.orders.IBOrderExecutor;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.orders.OrderUtils;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.ib.client.*;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.testng.Assert;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.Consumer;

public class TestUtils {
    public static final String accountNamePaper = "DU0000001"; // dtogni295
    public static final String accountNamePaper2 = "DU0000002"; // nokolx666/famfun102/dstrader-p2 - same pw as famfun101
    public static final String accountNameLive = "U0000005";
    public static final String accountNameLive2 = "U0000003";

    public static PortfolioHistory createSampleHistory() throws Exception {
        PortfolioHistory history = new PortfolioHistory();
        LocalDateTime dt = LocalDate.parse("2021-01-01").atTime(10,0);

        Portfolio portfolio = Portfolio.createPortfolioFromFile(PortfolioUtils.resourcePath("portfolio1.json"));
        portfolio.setCashValue(100);

        StockInfo spxl = portfolio.getStockInfoBySymbol("SPXL");
        spxl.setPosition(1);
        spxl.setPrice(100.0);
        spxl.setId(100);

        StockInfo iau = portfolio.getStockInfoBySymbol("IAU");
        iau.setPosition(1);
        iau.setPrice(50.0);
        iau.setId(101);

        portfolio.updateTotalMarketValue();
        portfolio.printBasics(Level.DEBUG);
        portfolio.getRunState().setProcessingDateTime(dt);
        history.put(dt, portfolio, null);

        dt = dt.plusDays(1);
        spxl.setPrice(120.0);
        iau.setPrice(45.0);
        portfolio.getRunState().setProcessingDateTime(dt);
        portfolio.updateTotalMarketValue();
        portfolio.printBasics(Level.DEBUG);
        history.put(dt, portfolio, null);
        return history;
    }

    public static StockInfo createStockInfo(PortfolioManager portfolioManager, String symbol, String type) throws CannotCreateStockInfo, MissingSymbolException, ConfigurationException {
        StockInfo si = StockInfo.builder()
                .symbol(symbol)
                .type(Types.SecType.valueOf(type))
                .build();
        si.afterLoad(false);
        if (portfolioManager!=null) {
            portfolioManager.getPortfolio().addStock(si);
        }
        return si;
    }

    public static void compareResourceToOutFile(String filename) throws IOException, URISyntaxException {
        byte[] f2 = Files.readAllBytes(PortfolioUtils.outPath(filename));
        byte[] f1 = Files.readAllBytes(Path.of(PortfolioUtils.resourcePath(filename)));
        System.out.println("f1 = " + new String(f1, StandardCharsets.UTF_8));
        System.out.println("f2 = " + new String(f2, StandardCharsets.UTF_8));
        Assert.assertEquals(f1, f2);
//        Assert.assertEquals(StringUtils.difference(
//                new String(f1, StandardCharsets.UTF_8),
//                new String(f2, StandardCharsets.UTF_8)), "");
        // TODO FIX COMPARE STRINGS
    }

    public static void compareResourceToOutJsonFile(String filename) throws IOException, URISyntaxException {
        byte[] f2 = Files.readAllBytes(PortfolioUtils.outPath(filename));
        byte[] f1 = Files.readAllBytes(Path.of(PortfolioUtils.resourcePath(filename)));
        // parse json from f1 into obj using gson
        Gson gson = new Gson();
        JsonObject obj1 = gson.fromJson(new String(f1, StandardCharsets.UTF_8), JsonObject.class);
        JsonObject obj2 = gson.fromJson(new String(f2, StandardCharsets.UTF_8), JsonObject.class);
//        JsonObject obj1 = (JsonObject) new JsonParser().parse(new String(f1, StandardCharsets.UTF_8));
//        JsonObject obj2 = (JsonObject) new JsonParser().parse(new String(f2, StandardCharsets.UTF_8));
        Assert.assertEquals(obj1, obj2);
    }


    public static StockOrder createStockMarketOrder(PortfolioManager portfolioManager, String symbol, double quantity)
            throws RunnableException, MissingSymbolException, ConfigurationException, NoPriceException {
        StockInfo stockInfo = createStockInfo(portfolioManager, symbol, "STK");
        portfolioManager.getPriceUpdateManager().updateMissingPrices();
        Order order = OrderUtils.createMarketOrder(stockInfo, quantity * stockInfo.getPrice());
        return new StockOrder(stockInfo, order);
    }
    public static StockOrder createStockMarketOrder(PortfolioManager portfolioManager, String symbol, double quantity, double price)
            throws RunnableException, MissingSymbolException, ConfigurationException, NoPriceException {
        StockInfo stockInfo = createStockInfo(portfolioManager, symbol, "STK");
        stockInfo.setPrice(price);
        Order order = OrderUtils.createMarketOrder(stockInfo, quantity * stockInfo.getPrice());
        return new StockOrder(stockInfo, order);
    }

    public static StockOrder createStockTrailingOrder(PortfolioManager portfolioManager, String symbol, String type,
              double quantity, double price, double trailingPct)
            throws CannotCreateStockInfo, MissingSymbolException, ConfigurationException {
        StockInfo stockInfo = createStockInfo(portfolioManager, symbol, type);
        stockInfo.setDeviationTrigger(trailingPct);
        stockInfo.setPrice(price);
        Order order = OrderUtils.createTrailingStopOrder(stockInfo, quantity);
        logOrder(order);
        return new StockOrder(stockInfo, order);
    }

    public static void logOrder(Order order) {
        System.out.println("[ORDER]" +
                " id:" + order.orderId() +
                ", account:" + order.account() +
                ", action:" + order.action() +
                ", orderType:" + order.orderType() +
                ", tif:" + order.tif() +
                ", totalQuantity:" + encodeIBValue(order.totalQuantity().value().doubleValue()) +
                ", cashQty:" + encodeIBValue(order.cashQty()) +
                ", lmtPrice:" + encodeIBValue(order.lmtPrice()) +
                ", auxPrice:" + encodeIBValue(order.auxPrice()) +
                ",\n " +
                "  trailingPercent:" + encodeIBValue(order.trailingPercent()) +
                ", trailStopPrice:" + encodeIBValue(order.trailStopPrice()) +
                ", lmtPriceOffset:" + encodeIBValue(order.lmtPriceOffset()) +
                ", discretionaryAmt:" + encodeIBValue(order.discretionaryAmt()) +
                ", triggerPrice:" + encodeIBValue(order.triggerPrice()) +
                ", adjStopPrice:" + encodeIBValue(order.adjustedStopPrice()) +
                ", adjStopLimitPrice:" + encodeIBValue(order.adjustedStopLimitPrice()) +
                ", adjTrailingAmount:" + encodeIBValue(order.adjustedTrailingAmount()) +
//                "\n, adjTrailingUnit:" + encodeIBValue(order.adjustableTrailingUnit()) +
                "");
    }

    private static String encodeIBValue(double value) {
        if (value == IBWrapper.UNDEF_DOUBLE) {
            return "N/A";
        }
        return ""+value;
    }

    public static void rebalancingOrderAuto(boolean live, String accountName, String symbol, String type, boolean fill,
                                            boolean sellOnly, Consumer<PortfolioManager> adjuster, OrderStatus expectedStatus)
            throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        rebalancingOrder(live, accountName, symbol, type, fill, sellOnly, 0, 0, adjuster, expectedStatus);
    }

    public static void rebalancingOrder(boolean live, String accountName, String symbol, String type, boolean fill,
                                        boolean sellOnly, double change, double qty, Consumer<PortfolioManager> adjuster, OrderStatus expectedStatus) throws RunnableException, CannotCreateStockInfo,
            UnsupportedOrderActionException, InsufficientCashException, OrderIdException, NoAccountException,
            NoPriceException, InterruptedException, MissingSymbolException, ConfigurationException,
            InvalidOrderTypeException {
        Configurator.setRootLevel(Level.DEBUG);
        IBWrapper ibWrapper = new IBWrapper();

        PortfolioManager pm = ibWrapper.getPortfolioManager();
        Portfolio p = pm.getPortfolio();
        p.setCashValue(100000.0);

        if (live) {
            ibWrapper.port = IBWrapper.tws_live_port;
        } else {
            ibWrapper.port = IBWrapper.ib_paper_port;
        }
        p.setAccountName(accountName);
        pm.getAccountManager().managedAccounts(accountName);

        p.deleteAllStocks();

        StockInfo stockInfo = TestUtils.createStockInfo(pm, symbol, type);
        p.addStock(stockInfo);

        ibWrapper.connect();
        // remove left overs
        ibWrapper.mainClient().reqGlobalCancel();

//        pm.getAccountManager().updateAccountList();
        pm.getAccountManager().updateCurrentAccount();
        pm.getPriceUpdateManager().updateMissingPrices();

        p.deleteAllStocks();

        if (adjuster != null) adjuster.accept(pm);
        IBOrderExecutor executor = new IBOrderExecutor(ibWrapper);
        p.addStock(stockInfo);

        Order order;
        if (change == 0) {
            if (stockInfo.getType() == Types.SecType.FUND || stockInfo.getType() == Types.SecType.CRYPTO) {
                change = 103.22;
//                qty = change / stockInfo.getPrice();
            } else {
                change = stockInfo.getPrice();
//                qty = 1;
            }
        }
        order = OrderUtils.createMarketOrder(stockInfo, change);
        Assert.assertNotNull(order.account());
        StockOrder stockOrder = new StockOrder(stockInfo, order);

        OrderStatusController osc = ibWrapper.getOrderStatusController();
        osc.setOrderExecutionTimeout(10*1000);

        boolean isOpen = true;
        try {
            TradingHours.validateTradingHours(LocalDateTime.now());
        } catch (MarketIsClosedException e) {
            isOpen = false;
        }

        // Order one
        if (!sellOnly) {
            Plan plan = new Plan();
            plan.addOrder(stockOrder);
            plan.reportPlan();
            executor.placeOrder(stockOrder, 10000.0);

            if (fill && isOpen) {
                Assert.assertTrue(osc.waitForPlanOrderStatus(plan, OrderStatus.Filled));
            } else {
                boolean submitted = osc.waitForPlanOrderStatus(plan, new Object[]{OrderStatus.Submitted, OrderStatus.PreSubmitted});
                Assert.assertTrue(submitted);
                IBOrderExecutor exec = new IBOrderExecutor(ibWrapper);
                for (StockOrder so : plan.getOrders()) {
                    exec.cancelOrder(so.order);
                }
            }
        }

        // Now revert
        order = OrderUtils.createMarketOrder(stockInfo, - change);
        stockOrder = new StockOrder(stockInfo, order);
        Plan plan = new Plan();
        plan.addOrder(stockOrder);
        plan.reportPlan();

        executor.placeOrder(stockOrder, 10000.0);

        if (fill && isOpen) {
            Assert.assertTrue(osc.waitForPlanOrderStatus(plan, expectedStatus));
        } else {
            boolean submitted = osc.waitForPlanOrderStatus(plan, new Object[]{OrderStatus.Submitted, OrderStatus.PreSubmitted});
            Assert.assertTrue(submitted);
            IBOrderExecutor exec = new IBOrderExecutor(ibWrapper);
            for (StockOrder so: plan.getOrders()) {
                exec.cancelOrder(so.order);
            }
        }

        ibWrapper.disconnect();
        Thread.sleep(500);
    }

    public static void createOrderUpdates(Object[][] orderUpdates, IBWrapper ibWrapper) {
        if (orderUpdates != null) {
            int id = 1;
            for (Object[] ou : orderUpdates) {
                String symbol = (String) ou[0];
                Types.Action action = (Types.Action) ou[1];
                OrderType type = (OrderType) ou[2];
                OrderStatus status = (OrderStatus) ou[3];

                OrderUpdate orderUpdate = createOrderUpdate(id, symbol, action, type, status);
                OrderStatusController osc = ibWrapper.getOrderStatusController();
                osc.addOrderUpdate(orderUpdate);
                id++;
            }
        }
    }

    public static OrderUpdate createOrderUpdate(int orderId, String symbol, Types.Action action, OrderType type, OrderStatus status) {
        OrderUpdate orderUpdate = new OrderUpdate();
        orderUpdate.setOrderId(orderId);
        orderUpdate.setStatus(status);
//        orderUpdate.setParentId(order.parentId());
//        orderUpdate.setClientId(order.clientId());
        orderUpdate.setOrderType(type);
        orderUpdate.setSymbol(symbol);
        orderUpdate.setAction(action);
        return orderUpdate;
    }

    public static Bar createBar(LocalDateTime time, double open, double high, double low, double close) {
        return new Bar(time.toString(), open, high, low, close, Decimal.get(5),6, Decimal.get(7.0));
    }
}
