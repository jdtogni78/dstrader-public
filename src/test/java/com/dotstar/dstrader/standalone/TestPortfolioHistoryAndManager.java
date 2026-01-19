package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.history.PortfolioHistory;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Tests for PortfolioHistory to improve coverage.
 */
@Test
public class TestPortfolioHistoryAndManager {

    @Test
    public void testPortfolioHistory_PutAndGet() {
        PortfolioHistory history = new PortfolioHistory();
        Portfolio portfolio = new Portfolio();
        portfolio.setName("Test Portfolio");

        LocalDateTime now = LocalDateTime.now();
        history.put(now, portfolio, "test-tag");

        Map<LocalDateTime, List<Portfolio>> data = history.getData();
        Assert.assertFalse(data.isEmpty());
        Assert.assertTrue(data.containsKey(now));
        Assert.assertEquals(data.get(now).size(), 1);
    }

    @Test
    public void testPortfolioHistory_PutMultipleSameDate() {
        PortfolioHistory history = new PortfolioHistory();
        Portfolio portfolio1 = new Portfolio();
        portfolio1.setName("Portfolio 1");
        Portfolio portfolio2 = new Portfolio();
        portfolio2.setName("Portfolio 2");

        LocalDateTime now = LocalDateTime.now();
        history.put(now, portfolio1, "tag1");
        history.put(now, portfolio2, "tag2");

        Map<LocalDateTime, List<Portfolio>> data = history.getData();
        Assert.assertEquals(data.get(now).size(), 2);
    }

    @Test
    public void testPortfolioHistory_PutDifferentDates() {
        PortfolioHistory history = new PortfolioHistory();
        Portfolio portfolio = new Portfolio();
        portfolio.setName("Multi Date");

        LocalDateTime date1 = LocalDateTime.of(2025, 1, 1, 10, 0);
        LocalDateTime date2 = LocalDateTime.of(2025, 1, 2, 10, 0);
        LocalDateTime date3 = LocalDateTime.of(2025, 1, 3, 10, 0);

        history.put(date1, portfolio, "day1");
        history.put(date2, portfolio, "day2");
        history.put(date3, portfolio, "day3");

        Assert.assertEquals(history.getData().size(), 3);
    }

    @Test
    public void testPortfolioHistory_Clear() {
        PortfolioHistory history = new PortfolioHistory();
        Portfolio portfolio = new Portfolio();
        portfolio.setName("Test");

        history.put(LocalDateTime.now(), portfolio, "tag");
        Assert.assertFalse(history.getData().isEmpty());

        history.clear();
        Assert.assertTrue(history.getData().isEmpty());
    }

    @Test
    public void testPortfolioHistory_GetDataReturnsTreeMap() {
        PortfolioHistory history = new PortfolioHistory();
        Portfolio portfolio = new Portfolio();

        // Add dates out of order
        LocalDateTime date3 = LocalDateTime.of(2025, 3, 1, 10, 0);
        LocalDateTime date1 = LocalDateTime.of(2025, 1, 1, 10, 0);
        LocalDateTime date2 = LocalDateTime.of(2025, 2, 1, 10, 0);

        history.put(date3, portfolio, "mar");
        history.put(date1, portfolio, "jan");
        history.put(date2, portfolio, "feb");

        // TreeMap should maintain sorted order
        Map<LocalDateTime, List<Portfolio>> data = history.getData();
        LocalDateTime[] keys = data.keySet().toArray(new LocalDateTime[0]);

        Assert.assertEquals(keys[0], date1);
        Assert.assertEquals(keys[1], date2);
        Assert.assertEquals(keys[2], date3);
    }

    @Test
    public void testPortfolioHistory_PortfolioCloning() {
        PortfolioHistory history = new PortfolioHistory();
        Portfolio original = new Portfolio();
        original.setName("Original");

        LocalDateTime now = LocalDateTime.now();
        history.put(now, original, "cloned");

        // Modify original after put
        original.setName("Modified");

        // The history should have the original name (cloned)
        Portfolio stored = history.getData().get(now).get(0);
        Assert.assertEquals(stored.getName(), "Original");
    }

    @Test
    public void testPortfolioHistory_EmptyInitially() {
        PortfolioHistory history = new PortfolioHistory();
        Assert.assertTrue(history.getData().isEmpty());
    }

    @Test
    public void testPortfolioHistory_ClearTwice() {
        PortfolioHistory history = new PortfolioHistory();
        Portfolio portfolio = new Portfolio();

        history.put(LocalDateTime.now(), portfolio, "tag");
        history.clear();
        history.clear();  // Should be safe to call twice

        Assert.assertTrue(history.getData().isEmpty());
    }
}
