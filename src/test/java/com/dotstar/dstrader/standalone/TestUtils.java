package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ib.client.Decimal;
import com.ib.client.Order;
import com.ib.client.Types;
import org.apache.logging.log4j.Level;
import org.testng.Assert;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class TestUtils {
    public static PortfolioHistory createSampleHistory() throws Exception {
        PortfolioHistory history = new PortfolioHistory();
        LocalDateTime dt = LocalDate.parse("2021-01-01").atTime(10,0);

        Portfolio portfolio = Portfolio.createPortfolio(PortfolioUtils.resourcePath("portfolio1.json"));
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

    public static StockInfo createStockInfo(PortfolioManager portfolioManager, String symbol, String type) throws CannotCreateStockInfo {
        StockInfo si = StockInfo.builder()
                .symbol(symbol)
                .type(Types.SecType.valueOf(type))
                .build();
        si.afterLoad();
        if (portfolioManager!=null) {
            portfolioManager.getPortfolio().add(si);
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
        JsonParser parser = new JsonParser();
        JsonObject obj = (JsonObject) parser.parse(new String(f1, StandardCharsets.UTF_8));
        JsonParser parser1 = new JsonParser();
        JsonObject obj1 = (JsonObject) parser1.parse(new String(f2, StandardCharsets.UTF_8));
        Assert.assertEquals(obj1, obj);
    }


    public static StockOrder createStockOrder(PortfolioManager portfolioManager, String symbol, int quantity) throws CannotCreateStockInfo {
        StockInfo stockInfo = createStockInfo(portfolioManager, symbol, "STK");
        Order order = createOrder(quantity);
        return new StockOrder(stockInfo, order);
    }

    public static StockOrder createStockOrder(PortfolioManager portfolioManager, String symbol, String type, int quantity) throws CannotCreateStockInfo {
        StockInfo stockInfo = createStockInfo(portfolioManager, symbol, type);
        Order order = createOrder(quantity);
        return new StockOrder(stockInfo, order);
    }

    private static Order createOrder(int quantity) {
        Order order = new Order();
        order.action(quantity > 0 ? Types.Action.BUY : Types.Action.SELL);
        order.orderType("MKT");
        order.totalQuantity(Decimal.get(Math.abs(quantity)));
        return order;
    }

}
