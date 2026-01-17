package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.utils.HolidayManager;
import java.time.LocalDate;

/**
 * Utility to refresh holidays from the API for specified years.
 * This will fetch from the API and update the local exchange_holidays.json file.
 *
 * Usage:
 *   java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays [exchange] [startYear] [endYear]
 *
 * Examples:
 *   java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays
 *   java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE
 *   java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE 2026 2028
 */
public class RefreshHolidays {
    public static void main(String[] args) {
        String exchange = args.length > 0 ? args[0] : "NYSE";
        int startYear = args.length > 1 ? Integer.parseInt(args[1]) : LocalDate.now().getYear();
        int endYear = args.length > 2 ? Integer.parseInt(args[2]) : startYear + 2;

        System.out.println("Refreshing holidays for " + exchange + " from " + startYear + " to " + endYear);

        HolidayManager manager = HolidayManager.getInstance();
        for (int year = startYear; year <= endYear; year++) {
            System.out.println("Fetching holidays for " + year + "...");
            try {
                manager.refreshFromAPI(exchange, year);
                System.out.println("✓ Successfully refreshed " + exchange + " " + year);
            } catch (Exception e) {
                System.err.println("✗ Failed to refresh " + exchange + " " + year + ": " + e.getMessage());
            }
        }

        System.out.println("\nHoliday refresh complete. Local file updated at: exchange_holidays.json");
    }
}
