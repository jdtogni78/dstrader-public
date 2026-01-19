package com.dotstar.dstrader.portfolio.utils;

import org.json.JSONObject;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generates NYSE holiday data programmatically using rules.
 *
 * Usage:
 *   // Generate for a single year
 *   Map<LocalDate, String> holidays = HolidayDataGenerator.generateNYSEHolidays(2025);
 *
 *   // Generate JSON for multiple years
 *   String json = HolidayDataGenerator.generateJSON(2020, 2027);
 */
public class HolidayDataGenerator {

    /**
     * Generate NYSE holidays for a given year.
     * Returns map of date -> holiday name.
     */
    public static Map<LocalDate, String> generateNYSEHolidays(int year) {
        Map<LocalDate, String> holidays = new LinkedHashMap<>();

        // New Year's Day - Jan 1 (observed if weekend)
        addObserved(holidays, LocalDate.of(year, Month.JANUARY, 1), "New Year's Day");

        // MLK Day - 3rd Monday of January
        holidays.put(nthDayOfWeek(year, Month.JANUARY, DayOfWeek.MONDAY, 3),
                "Martin Luther King, Jr. Day");

        // Presidents' Day - 3rd Monday of February
        holidays.put(nthDayOfWeek(year, Month.FEBRUARY, DayOfWeek.MONDAY, 3),
                "Presidents' Day");

        // Good Friday - Friday before Easter Sunday
        holidays.put(calculateGoodFriday(year), "Good Friday");

        // Memorial Day - Last Monday of May
        holidays.put(lastDayOfWeek(year, Month.MAY, DayOfWeek.MONDAY),
                "Memorial Day");

        // Juneteenth - June 19 (observed if weekend) - started 2021
        if (year >= 2021) {
            addObserved(holidays, LocalDate.of(year, Month.JUNE, 19), "Juneteenth");
        }

        // Independence Day - July 4 (observed if weekend)
        addObserved(holidays, LocalDate.of(year, Month.JULY, 4), "Independence Day");

        // Labor Day - 1st Monday of September
        holidays.put(nthDayOfWeek(year, Month.SEPTEMBER, DayOfWeek.MONDAY, 1),
                "Labor Day");

        // Thanksgiving - 4th Thursday of November
        holidays.put(nthDayOfWeek(year, Month.NOVEMBER, DayOfWeek.THURSDAY, 4),
                "Thanksgiving Day");

        // Christmas - Dec 25 (observed if weekend)
        addObserved(holidays, LocalDate.of(year, Month.DECEMBER, 25), "Christmas Day");

        return holidays;
    }

    /**
     * Add holiday with weekend observation rules.
     * If Saturday -> observed Friday. If Sunday -> observed Monday.
     */
    private static void addObserved(Map<LocalDate, String> holidays, LocalDate date, String name) {
        LocalDate observed = date;
        String suffix = "";

        if (date.getDayOfWeek() == DayOfWeek.SATURDAY) {
            observed = date.minusDays(1); // Friday
            suffix = " (observed)";
        } else if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            observed = date.plusDays(1); // Monday
            suffix = " (observed)";
        }

        holidays.put(observed, name + suffix);
    }

    /**
     * Get nth occurrence of a day-of-week in a month.
     * Example: nthDayOfWeek(2025, JANUARY, MONDAY, 3) -> 3rd Monday of Jan 2025
     */
    private static LocalDate nthDayOfWeek(int year, Month month, DayOfWeek dow, int n) {
        LocalDate first = LocalDate.of(year, month, 1)
                .with(TemporalAdjusters.firstInMonth(dow));
        return first.plusWeeks(n - 1);
    }

    /**
     * Get last occurrence of a day-of-week in a month.
     */
    private static LocalDate lastDayOfWeek(int year, Month month, DayOfWeek dow) {
        return LocalDate.of(year, month, 1)
                .with(TemporalAdjusters.lastInMonth(dow));
    }

    /**
     * Calculate Good Friday (Friday before Easter Sunday).
     * Uses Anonymous Gregorian algorithm.
     */
    private static LocalDate calculateGoodFriday(int year) {
        return calculateEaster(year).minusDays(2);
    }

    /**
     * Calculate Easter Sunday using Anonymous Gregorian algorithm.
     */
    private static LocalDate calculateEaster(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }

    /**
     * Generate JSON string for exchange_holidays.json format.
     */
    public static String generateJSON(int startYear, int endYear) {
        JSONObject root = new JSONObject();
        JSONObject nyse = new JSONObject();

        for (int year = startYear; year <= endYear; year++) {
            JSONObject yearData = new JSONObject();
            Map<LocalDate, String> holidays = generateNYSEHolidays(year);

            for (Map.Entry<LocalDate, String> entry : holidays.entrySet()) {
                JSONObject holidayInfo = new JSONObject();
                holidayInfo.put("name", entry.getValue());
                holidayInfo.put("early_close", JSONObject.NULL);
                yearData.put(entry.getKey().toString(), holidayInfo);
            }

            nyse.put(String.valueOf(year), yearData);
        }

        root.put("NYSE", nyse);
        return root.toString(2);
    }

    /**
     * Main method to regenerate exchange_holidays.json
     */
    public static void main(String[] args) {
        System.out.println(generateJSON(2020, 2030));
    }
}
