package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.RunReport;
import com.dotstar.dstrader.portfolio.exceptions.MarketIsClosedException;

import java.time.*;
import java.time.format.DateTimeFormatter;

public class TradingHours {
    public static void validateTradingHours(LocalDateTime tradingDate) throws MarketIsClosedException {
        validateWeekends(tradingDate);
        validateHours(tradingDate);

        String latest = "2028-01-01";
        if (!tradingDate.toLocalDate().isBefore(LocalDate.parse(latest))) {
            RunReport.loggedError("Need to review holidays by " + latest + " - trading date is " + tradingDate.toLocalDate());
            return;
        }
        //https://www.nyse.com/markets/hours-calendars
        validateHolidays(tradingDate);

        if (!tradingDate.toLocalDate().isBefore(LocalDate.parse(latest).minusDays(90))) {
            RunReport.loggedWarn("Need to review holidays by " + latest);
        }
    }

    public static boolean isMarketOpen(LocalDateTime tradingDate) {
        try {
            validateTradingHours(tradingDate);
        } catch (Exception e) {
            return false;
        }
        return true;
    }

    public static void validateHours(LocalDateTime tradingDate) throws MarketIsClosedException {
        ZoneId zone = ZoneId.of("America/New_York");
        ZoneId here = ZoneId.systemDefault();

        ZonedDateTime open = tradingDate.toLocalDate().atTime(9, 30).atZone(zone).withZoneSameInstant(here);
        ZonedDateTime close = tradingDate.toLocalDate().atTime(16, 0).atZone(zone).withZoneSameInstant(here);
        ZonedDateTime tmp = tradingDate.atZone(here);

        if (tmp.isBefore(open)) {
            throw new MarketIsClosedException("Market opens at " + PortfolioUtils.dateTimeDashFormatter.format(open) +
                ", but its too early " + PortfolioUtils.dateTimeDashFormatter.format(tmp));
        }
        if (tmp.isAfter(close)) {
            throw new MarketIsClosedException("Market closes at " + PortfolioUtils.dateTimeDashFormatter.format(close) +
                    ", now its too late " + PortfolioUtils.dateTimeDashFormatter.format(tmp));
        }
    }

    public static void validateWeekends(LocalDateTime tradingDate) throws MarketIsClosedException {
        switch (tradingDate.getDayOfWeek()) {
            case SATURDAY, SUNDAY -> throw new MarketIsClosedException("Today is a weekend - " + tradingDate.getDayOfWeek().toString());
        }
    }


    // nyse holidays: https://www.nyse.com/markets/hours-calendars
    public static void validateHolidays(LocalDateTime tradingDate) throws MarketIsClosedException {
        String[][] calendar = new String[][]{
                {"New Years Day",                 "January 2, 2023",   "January 1, 2024",   "January 1, 2025",   "January 1, 2026",   "January 1, 2027"},
                {"Martin Luther King, Jr. Day",   "January 16, 2023",  "January 15, 2024",  "January 20, 2025",  "January 19, 2026",  "January 18, 2027"},
                {"Washington's Birthday",         "February 20, 2023", "February 19, 2024", "February 17, 2025", "February 16, 2026", "February 15, 2027"},
                {"Good Friday",                   "April 7, 2023",     "March 29, 2024",    "April 18, 2025",    "April 3, 2026",     "March 26, 2027"},
                {"Memorial Day",                  "May 29, 2023",      "May 27, 2024",      "May 26, 2025",      "May 31, 2026",      "May 31, 2027"},
                {"Juneteenth",                                         "June 19, 2024",     "June 19, 2025",     "June 19, 2026",     "June 18, 2027"},
                {"Independence Day",              "July 4, 2023",      "July 4, 2024",      "July 4, 2025",      "July 3, 2026",      "July 5, 2027"},
                {"Labor Day",                     "September 4, 2023", "September 2, 2024", "September 1, 2025", "September 7, 2026", "September 6, 2027"},
                {"Thanksgiving Day",              "November 23, 2023", "November 28, 2024", "November 27, 2025", "November 26, 2026", "November 25, 2027"},
                {"Christmas Day",                 "December 25, 2023", "December 25, 2024", "December 25, 2025", "December 25, 2026", "December 24, 2027"},
        };

        for (String[] holidays : calendar) {
            String holiday = holidays[0];
            for (int i = 1; i < holidays.length; i++) {
                LocalDate date = LocalDate.parse(holidays[i], DateTimeFormatter.ofPattern("MMMM d, yyyy"));
                if (date.isEqual(tradingDate.toLocalDate())) {
                    throw new MarketIsClosedException("Today is a holiday " + holiday + " " + holidays[i]);
                }
            }
        }
    }
}
