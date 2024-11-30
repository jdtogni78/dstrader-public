package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.ib.client.Bar;
import com.ib.client.Decimal;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static com.dotstar.dstrader.portfolio.history.PriceCache.PriceType.*;

@Test
public class TestPriceCache {

    public void testPriceCache() throws Exception {
        PriceCache main = PriceCache.mainCache();
        main.clear();
        String symbol = "SPXL";
        Bar bar = new Bar(symbol, 1.0,2.0,3.0,4.0, Decimal.get(5),6, Decimal.get(7.0));
        LocalDateTime date = LocalDate.of(2010,11,12).atTime(10,0);

        Assert.assertEquals(main.hasCachedPrices(symbol, date, date),false);
        Assert.assertEquals(main.get(date, symbol), null);

        System.out.println("main.jsonStringPriceCache() = " + main.jsonStringPriceCache());
        main.put(symbol, date, bar);
        Assert.assertEquals(main.get(date, symbol), bar.close());
        Assert.assertEquals(main.get(date, symbol, PRICE_HIGH), bar.high());

        System.out.println("main.jsonStringPriceCache() = " + main.jsonStringPriceCache());
        main.setCachedPrices(symbol, date, date);

        Assert.assertEquals(main.hasCachedPrices(symbol,date,date),true);

        // we currently store key depending on request date range
        Assert.assertEquals(main.hasCachedPrices(symbol, date.minusDays(1), date),true);
        Assert.assertEquals(main.hasCachedPrices(symbol, date, date.plusDays(1)),true);
        Assert.assertEquals(main.hasCachedPrices(symbol, date.minusDays(2), date.minusDays(1)),false);
        Assert.assertEquals(main.hasCachedPrices(symbol, date.plusDays(1), date.plusDays(2)),false);

        Assert.assertEquals(main.get(date, symbol), bar.close());
        main.saveCache("testCache.json");

        TestUtils.compareResourceToOutJsonFile("testCache.json");

        main.clear();

        Assert.assertEquals(main.hasCachedPrices(symbol,date,date),false);
        Assert.assertEquals(main.get(date, symbol), null);

        main = PriceCache.loadCache("testCache.json");
        System.out.println("main.jsonStringPriceCache() = " + main.jsonStringPriceCache());

        System.out.println("main.get = " + main.get(date, symbol) + " bar.close() = " + bar.close());
        System.out.println("main.get PRICE_HIGH = " + main.get(date, symbol, PRICE_HIGH) + " bar.high() = " + bar.high());
        System.out.println("main.get PRICE_LOW = " + main.get(date, symbol, PRICE_LOW) + " bar.low() = " + bar.low());
        System.out.println("main.get PRICE_CLOSE = " + main.get(date, symbol, PRICE_CLOSE) + " bar.close() = " + bar.close());
        System.out.println("main.get PRICE_OPEN = " + main.get(date, symbol, PRICE_OPEN) + " bar.open() = " + bar.open());

        Assert.assertEquals(main.get(date, symbol), bar.close());
        Assert.assertEquals(main.get(date, symbol, PRICE_HIGH),  bar.high());
        Assert.assertEquals(main.get(date, symbol, PRICE_LOW),   bar.low());
        Assert.assertEquals(main.get(date, symbol, PRICE_CLOSE), bar.close());
        Assert.assertEquals(main.get(date, symbol, PRICE_OPEN),  bar.open());

        Assert.assertNotEquals(main.get(date, symbol, PRICE_LOW),   bar.high());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_CLOSE), bar.high());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_OPEN),  bar.high());

        Assert.assertNotEquals(main.get(date, symbol, PRICE_HIGH),  bar.low());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_CLOSE), bar.low());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_OPEN),  bar.low());

        Assert.assertNotEquals(main.get(date, symbol, PRICE_HIGH),  bar.close());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_LOW),   bar.close());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_OPEN),  bar.close());

        Assert.assertNotEquals(main.get(date, symbol, PRICE_HIGH),  bar.open());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_LOW),   bar.open());
        Assert.assertNotEquals(main.get(date, symbol, PRICE_CLOSE), bar.open());

        Assert.assertNull(main.get(date, symbol, null));
        Assert.assertTrue(main.hasCachedPrices(symbol, date, date));

    }
}
