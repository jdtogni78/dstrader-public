package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.utils.HolidayManager;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.LocalDate;

@Test
public class TestHolidayManager {

    @DataProvider(name = "holidays")
    public Object[][] dpHolidays() {
        return new Object[][]{
                {"NYSE", LocalDate.of(2024, 1, 1), true, "New Year's Day"},
                {"NYSE", LocalDate.of(2024, 1, 15), true, "MLK Day"},
                {"NYSE", LocalDate.of(2024, 7, 4), true, "Independence Day"},
                {"NYSE", LocalDate.of(2024, 12, 25), true, "Christmas"},
                {"NYSE", LocalDate.of(2025, 1, 1), true, "New Year's Day"},
                {"NYSE", LocalDate.of(2025, 6, 19), true, "Juneteenth"},
                {"NYSE", LocalDate.of(2026, 1, 1), true, "New Year's Day"},
                {"NYSE", LocalDate.of(2026, 7, 3), true, "Independence Day (observed)"},
                {"NYSE", LocalDate.of(2027, 12, 24), true, "Christmas (observed)"},

                // Non-holidays
                {"NYSE", LocalDate.of(2024, 1, 2), false, "Regular trading day"},
                {"NYSE", LocalDate.of(2024, 3, 15), false, "Regular trading day"},
                {"NYSE", LocalDate.of(2025, 2, 5), false, "Regular trading day"},
        };
    }

    @Test(dataProvider = "holidays")
    public void testIsHoliday(String exchange, LocalDate date, boolean expectedHoliday, String description) {
        HolidayManager manager = HolidayManager.getInstance();
        boolean isHoliday = manager.isHoliday(date, exchange);

        Assert.assertEquals(isHoliday, expectedHoliday,
                String.format("Date %s should %s be a holiday (%s)",
                        date, expectedHoliday ? "" : "NOT", description));
    }

    @Test
    public void testHolidayCache() {
        HolidayManager manager = HolidayManager.getInstance();

        // First call should load from API or local file
        LocalDate newYears2024 = LocalDate.of(2024, 1, 1);
        boolean isHoliday1 = manager.isHoliday(newYears2024, "NYSE");

        // Second call should use cache
        boolean isHoliday2 = manager.isHoliday(newYears2024, "NYSE");

        Assert.assertTrue(isHoliday1);
        Assert.assertEquals(isHoliday1, isHoliday2);
    }

    @Test
    public void testMultipleYears() {
        HolidayManager manager = HolidayManager.getInstance();

        // Test that manager can handle multiple years
        LocalDate christmas2024 = LocalDate.of(2024, 12, 25);
        LocalDate christmas2025 = LocalDate.of(2025, 12, 25);
        LocalDate christmas2026 = LocalDate.of(2026, 12, 25);

        Assert.assertTrue(manager.isHoliday(christmas2024, "NYSE"));
        Assert.assertTrue(manager.isHoliday(christmas2025, "NYSE"));
        Assert.assertTrue(manager.isHoliday(christmas2026, "NYSE"));
    }

    @Test
    public void testSingletonPattern() {
        HolidayManager instance1 = HolidayManager.getInstance();
        HolidayManager instance2 = HolidayManager.getInstance();

        Assert.assertSame(instance1, instance2, "HolidayManager should be a singleton");
    }

    @Test
    public void testLocalFileFallback() {
        // Test that the local file fallback works
        // This test relies on exchange_holidays.json being in local dir or resources
        HolidayManager manager = HolidayManager.getInstance();

        // Test a known holiday from the file
        LocalDate mlkDay2025 = LocalDate.of(2025, 1, 20);
        boolean isHoliday = manager.isHoliday(mlkDay2025, "NYSE");

        Assert.assertTrue(isHoliday, "Should load holiday from local file or resource file");
    }

    @Test
    public void testGetHolidayName() {
        HolidayManager manager = HolidayManager.getInstance();
        LocalDate mlkDay2025 = LocalDate.of(2025, 1, 20);

        String name = manager.getHolidayName(mlkDay2025, "NYSE");
        Assert.assertTrue(name.contains("Martin Luther King") || name.contains("MLK"),
                "Holiday name should contain 'Martin Luther King' or 'MLK', got: " + name);
    }

    @Test
    public void testGetHolidayNameForNonHoliday() {
        HolidayManager manager = HolidayManager.getInstance();
        LocalDate regularDay = LocalDate.of(2025, 2, 5);

        String name = manager.getHolidayName(regularDay, "NYSE");
        Assert.assertEquals(name, "Unknown Holiday",
                "Non-holiday should return 'Unknown Holiday'");
    }
}
