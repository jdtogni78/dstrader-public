package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.exceptions.MarketIsClosedException;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.*;
import java.time.format.DateTimeFormatter;

@Test
public class TestTradingHours {
    @DataProvider(name="hours")
    public Object[][] dpHours() {
        return new Object[][]{
                {2021, 4, 29, 6, 29, false, "early"},
                {2021, 4, 29, 6, 30, true,  ""},
                {2021, 4, 29, 13, 0, true,  ""},
                {2021, 4, 29, 13, 1, false, "late"},
        };
    }
    @Test(dataProvider = "hours")
    public void testHours(int year, int month, int day, int hour, int minute, boolean ok, String why) {
        try {
            TradingHours.validateHours(LocalDateTime.of(year, month, day, hour, minute));
            Assert.assertTrue(ok);
        } catch (MarketIsClosedException e) {
            e.printStackTrace();
            Assert.assertFalse(ok);
            Assert.assertTrue(e.getMessage().contains(why));
        }
    }

    public void testWeekend() {
        for (int i = 0; i < 7; i++) {
            LocalDateTime when = LocalDateTime.of(2021,5,3+i, 10,0);
            System.out.println("when = " + when.format(PortfolioUtils.dateTimeDashFormatter) + " " + when.getDayOfWeek());
            try {
                TradingHours.validateWeekends(when);
                Assert.assertTrue(i<=4);
            } catch (MarketIsClosedException e) {
                e.printStackTrace();
                Assert.assertTrue(i>4);
            }
        }
    }

    @DataProvider(name="holidays")
    public Object[][] dpHolidays() {
        return new Object[][]{
                {"Martin Luther King, Jr. Day", "January 16, 2023", true},
                {"Washington's Birthday", "February 20, 2023", true},
                {"Good Friday", "April 7, 2023", true},
                {"Memorial Day", "May 29, 2023", true},
                {"Independence Day", "July 4, 2023", true},
                {"Labor Day", "September 4, 2023", true},
                {"Thanksgiving Day", "November 23, 2023", true},
                {"Christmas Day", "December 25, 2023", true},
                {"Christmas Day", "December 24, 2023", false},
                {"Christmas Day", "December 26, 2023", false},
                {"New Years Day", "January 2, 2021", false},
                {"New Years Day", "December 31, 2020", false},
                {"New Years Day", "January 2, 2023", true},
                {"New Years Day", "January 1, 2024", true},
                {"New Years Day", "January 1, 2025", true},
        };
    }
    @Test(dataProvider = "holidays")
    public void testHolidays(String what, String when, boolean isHoliday) {
        LocalDateTime date = LocalDate.parse(when, DateTimeFormatter.ofPattern("MMMM d, yyyy")).atTime(10,0);
        try {
            TradingHours.validateHolidays(date);
            Assert.assertFalse(isHoliday);
        } catch (MarketIsClosedException e) {
            e.printStackTrace();
            Assert.assertTrue(isHoliday);
            Assert.assertTrue(e.getMessage().contains(what));
        }
    }

    @Test(expectedExceptions = MarketIsClosedException.class)
    public void testLastHolidaySetup() throws MarketIsClosedException {
        // open right before
        TradingHours.validateTradingHours(LocalDateTime.of(2025,12,31,10,0));
        // exception here
        TradingHours.validateTradingHours(LocalDateTime.of(2026,1,3,10,0));
    }

    public void testTime() {
        ZoneId zone = ZoneId.of("America/New_York");
        ZoneId here = ZoneId.systemDefault();

        LocalTime time = LocalTime.parse("10:44");
        ZonedDateTime nTime = LocalDate.now().atTime(time).atZone(zone).withZoneSameInstant(here);
        Assert.assertEquals(nTime.getHour(), 7);
    }
}
