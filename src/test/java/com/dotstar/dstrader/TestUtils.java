package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.Portfolio;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.PortfolioUtils;
import com.dotstar.dstrader.portfolio.StockInfo;
import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import org.apache.log4j.Level;
import org.testng.Assert;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

public class TestUtils {
    public static PortfolioHistory createSampleHistory() throws Exception {
        PortfolioHistory history = new PortfolioHistory();
        LocalDate dt = LocalDate.parse("2021-01-01");

        Portfolio portfolio = Portfolio.createPortfolio("portfolio1.json");
        portfolio.setCashValue(100);

        StockInfo spxl = portfolio.getStockInfoBySymbol("SPXL");
        StockInfo iau = portfolio.getStockInfoBySymbol("IAU");
        spxl.setPosition(1);
        iau.setPosition(1);

        spxl.setPrice(100.0);
        iau.setPrice(50.0);
        portfolio.updateTotalMarketValue();
        portfolio.printBasics(Level.DEBUG);
        history.put(dt, portfolio, null);

        dt = dt.plusDays(1);
        spxl.setPrice(120.0);
        iau.setPrice(45.0);
        portfolio.updateTotalMarketValue();
        portfolio.printBasics(Level.DEBUG);
        history.put(dt, portfolio, null);
        return history;
    }

    static StockInfo createStockInfo(String symbol) {
        StockInfo si = StockInfo.builder()
                .symbol(symbol)
                .build().StockContract(symbol);
        if (PortfolioManager.mainPortfolioManager()!=null) {
            PortfolioManager.mainPortfolioManager().getPortfolio().add(si);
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
}
