package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.history.PriceCache;
import com.ib.client.Bar;
import com.ib.client.Decimal;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Test
public class TestPriceCache {

    public void testPriceCache() throws Exception {
        PriceCache main = PriceCache.mainCache();
        main.clear();
        String symbol = "SPXL";
        Bar bar = new Bar(symbol, 1.0,2.0,3.0,4.0, Decimal.get(5),6, Decimal.get(7.0));
        LocalDateTime date = LocalDate.of(2010,11,12).atTime(10,0);

        Assert.assertEquals(main.hasCachedPrices(symbol,date,date),false);
        Assert.assertEquals(main.get(date, symbol), null);

        main.put(symbol, date, bar);
        Assert.assertEquals(main.get(date, symbol).doubleValue(), bar.close());

        main.setCachedPrices(symbol, date, date);

        Assert.assertEquals(main.hasCachedPrices(symbol,date,date),true);

        // we currently store key depending on request date range
        Assert.assertEquals(main.hasCachedPrices(symbol,date.minusDays(1),date),false);
        Assert.assertEquals(main.hasCachedPrices(symbol,date,date.plusDays(1)),false);
        Assert.assertEquals(main.hasCachedPrices(symbol,date.minusDays(2),date.minusDays(1)),false);
        Assert.assertEquals(main.hasCachedPrices(symbol,date.plusDays(1),date.plusDays(2)),false);

        Assert.assertEquals(main.get(date, symbol).doubleValue(), bar.close());
        main.saveCache("testCache.json");

        TestUtils.compareResourceToOutJsonFile("testCache.json");

        main.clear();

        Assert.assertEquals(main.hasCachedPrices(symbol,date,date),false);
        Assert.assertEquals(main.get(date, symbol), null);

        main = PriceCache.loadCache("testCache.json");

        Assert.assertEquals(main.get(date, symbol).doubleValue(), bar.close());
        Assert.assertEquals(main.hasCachedPrices(symbol,date,date),true);

    }
}
