package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.portfolio.exceptions.MarketIsClosedException;

import java.time.*;
import java.time.format.DateTimeFormatter;

public class TradingHours {
    public static void validateTradingHours(LocalDateTime tradingDate) throws MarketIsClosedException {
        validateWeekends(tradingDate);
        //https://www.nyse.com/markets/hours-calendars
        validateHolidays(tradingDate);
        if (!tradingDate.toLocalDate().isBefore(LocalDate.parse("2024-01-01"))) {
            throw new MarketIsClosedException("Need to review holidays after 2024");
        }

        validateHours(tradingDate);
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

    public static void validateHolidays(LocalDateTime tradingDate) throws MarketIsClosedException {
        String[][] calendar = new String[][]{
                {"New Years Day", "January 1, 2021"},
                {"Martin Luther King, Jr. Day", "January 18, 2021"},
                {"Washington's Birthday", "February 15, 2021"},
                {"Good Friday", "April 2, 2021"},
                {"Memorial Day", "May 31, 2021"},
                {"Independence Day", "July 5, 2021"},
                {"Labor Day", "September 6, 2021"},
                {"Thanksgiving Day", "November 25, 2021"},
                {"Christmas Day", "December 24, 2021"},
                {"Martin Luther King, Jr. Day", "January 17, 2022"},
                {"Washington's Birthday", "February 21, 2022"},
                {"Good Friday", "April 15, 2022"},
                {"Memorial Day", "May 30, 2022"},
                {"Independence Day", "July 4, 2022"},
                {"Labor Day", "September 5, 2022"},
                {"Thanksgiving Day", "November 24, 2022"},
                {"Christmas Day", "December 26, 2022"},
                {"New Years Day", "January 2, 2023"},
                {"Martin Luther King, Jr. Day", "January 16, 2023"},
                {"Washington's Birthday", "February 20, 2023"},
                {"Good Friday", "April 7, 2023"},
                {"Memorial Day", "May 29, 2023"},
                {"Independence Day", "July 4, 2023"},
                {"Labor Day", "September 4, 2023"},
                {"Thanksgiving Day", "November 23, 2023"},
                {"Christmas Day", "December 25, 2023"},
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
