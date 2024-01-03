package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.portfolio.exceptions.MarketIsClosedException;

import java.time.*;
import java.time.format.DateTimeFormatter;

public class TradingHours {
    public static void validateTradingHours(LocalDateTime tradingDate) throws MarketIsClosedException {
        validateWeekends(tradingDate);
        //https://www.nyse.com/markets/hours-calendars
        validateHolidays(tradingDate);
        if (!tradingDate.toLocalDate().isBefore(LocalDate.parse("2026-01-01"))) {
            throw new MarketIsClosedException("Need to review holidays by 2026");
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
                {"Christmas Day",                 "December 25, 2023", "December 25, 2024", "December 25, 2025", },
                {"Good Friday",                   "April 7, 2023",     "March 29, 2024",    "April 18, 2025",    },
                {"Independence Day",              "July 4, 2023",      "July 4, 2024",      "July 4, 2025",      },
                {"Labor Day",                     "September 4, 2023", "September 2, 2024", "September 1, 2025", },
                {"Martin Luther King, Jr. Day",   "January 16, 2023",  "January 15, 2024",  "January 20, 2025",  },
                {"Memorial Day",                  "May 29, 2023",      "May 27, 2024",      "May 26, 2025",      },
                {"New Years Day",                 "January 2, 2023",   "January 1, 2024",   "January 1, 2025",   },
                {"Washington's Birthday",         "February 20, 2023", "February 19, 2024", "February 17, 2025", },
                {"Thanksgiving Day",              "November 23, 2023", "November 28, 2024", "November 27, 2025", },
                {"Juneteenth National Independence Day",               "June 19, 2024",     "June 19, 2025",     },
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
