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
    // Holiday validation now uses HolidayManager for centralized management
    public static void validateHolidays(LocalDateTime tradingDate) throws MarketIsClosedException {
        LocalDate date = tradingDate.toLocalDate();
        if (HolidayManager.getInstance().isHoliday(date, "NYSE")) {
            String holidayName = HolidayManager.getInstance().getHolidayName(date, "NYSE");
            throw new MarketIsClosedException("Today is a holiday: " + holidayName);
        }
    }
}
