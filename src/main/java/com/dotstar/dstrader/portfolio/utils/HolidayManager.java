package com.dotstar.dstrader.portfolio.utils;

import org.json.JSONObject;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class HolidayManager {
    private static final Logger log = LogManager.getLogger(HolidayManager.class);
    private static final String HOLIDAYS_FILE_PATH = "exchange_holidays.json";
    private static HolidayManager instance;

    // Cache: exchange -> year -> date -> holiday name
    private final Map<String, Map<Integer, Map<LocalDate, String>>> holidayCache;

    private HolidayManager() {
        this.holidayCache = new ConcurrentHashMap<>();
    }

    public static synchronized HolidayManager getInstance() {
        if (instance == null) {
            instance = new HolidayManager();
        }
        return instance;
    }

    /**
     * Check if date is a holiday for given exchange
     * Two-tier fallback: API -> Local file
     */
    public boolean isHoliday(LocalDate date, String exchange) {
        int year = date.getYear();

        // Check cache first
        if (isCached(exchange, year, date)) {
            return true;
        }

        // Load holidays for this year if not cached
        if (!isYearLoaded(exchange, year)) {
            loadHolidays(exchange, year);
        }

        return isCached(exchange, year, date);
    }

    /**
     * Three-tier loading strategy: API -> Local File -> Generated
     */
    private void loadHolidays(String exchange, int year) {
        // Tier 1: Try API
        try {
            Map<LocalDate, String> holidays = HolidayAPIClient.fetchHolidays(exchange, year);

            // Validate: NYSE should have at least 9 holidays per year
            if ("NYSE".equals(exchange) && holidays.size() < 9) {
                log.warn("API returned incomplete data for {} {}: only {} holidays",
                    exchange, year, holidays.size());
                throw new Exception("Incomplete holiday data from API");
            }

            cacheHolidays(exchange, year, holidays);

            // Save to local file for future fallback
            saveToLocalFile(exchange, year, holidays);

            log.info("Loaded holidays from API: {} {} ({} holidays)",
                exchange, year, holidays.size());
            return;
        } catch (Exception e) {
            log.warn("Failed to load holidays from API: {}", e.getMessage());
        }

        // Tier 2: Try local file
        try {
            Map<LocalDate, String> holidays = loadFromLocalFile(exchange, year);

            // Validate: NYSE should have at least 9 holidays per year
            if ("NYSE".equals(exchange) && holidays.size() < 9) {
                log.warn("Local file has incomplete data for {} {}: only {} holidays",
                    exchange, year, holidays.size());
                throw new Exception("Incomplete holiday data from local file");
            }

            cacheHolidays(exchange, year, holidays);
            log.info("Loaded holidays from local file: {} {} ({} holidays)",
                exchange, year, holidays.size());
            return;
        } catch (Exception e) {
            log.warn("Failed to load holidays from local file: {}", e.getMessage());
        }

        // Tier 3: Generate holidays programmatically (NYSE only)
        if ("NYSE".equals(exchange)) {
            Map<LocalDate, String> holidays = HolidayDataGenerator.generateNYSEHolidays(year);
            cacheHolidays(exchange, year, holidays);
            log.info("Generated holidays for: {} {} ({} holidays)",
                exchange, year, holidays.size());
            return;
        }

        throw new RuntimeException("Unable to load holidays for " + exchange + " " + year);
    }

    private Map<LocalDate, String> loadFromResource(String exchange, int year) throws Exception {
        InputStream is = getClass().getResourceAsStream("/exchange_holidays.json");
        if (is == null) {
            throw new Exception("Resource file not found");
        }

        String json = new String(is.readAllBytes());
        JSONObject root = new JSONObject(json);
        JSONObject exchangeData = root.getJSONObject(exchange);
        JSONObject yearData = exchangeData.getJSONObject(String.valueOf(year));

        Map<LocalDate, String> holidays = new HashMap<>();
        for (String dateStr : yearData.keySet()) {
            LocalDate date = LocalDate.parse(dateStr);
            JSONObject holidayInfo = yearData.getJSONObject(dateStr);
            String name = holidayInfo.getString("name");
            holidays.put(date, name);
        }

        return holidays;
    }

    private boolean isCached(String exchange, int year, LocalDate date) {
        return holidayCache.containsKey(exchange)
            && holidayCache.get(exchange).containsKey(year)
            && holidayCache.get(exchange).get(year).containsKey(date);
    }

    private boolean isYearLoaded(String exchange, int year) {
        return holidayCache.containsKey(exchange)
            && holidayCache.get(exchange).containsKey(year);
    }

    private void cacheHolidays(String exchange, int year, Map<LocalDate, String> holidays) {
        holidayCache.putIfAbsent(exchange, new ConcurrentHashMap<>());
        holidayCache.get(exchange).put(year, holidays);
    }

    public void refreshFromAPI(String exchange, int year) {
        if (holidayCache.containsKey(exchange)) {
            holidayCache.get(exchange).remove(year);
        }
        loadHolidays(exchange, year);
    }

    /**
     * Get holiday name for a specific date
     */
    public String getHolidayName(LocalDate date, String exchange) {
        int year = date.getYear();

        if (!isYearLoaded(exchange, year)) {
            loadHolidays(exchange, year);
        }

        if (holidayCache.containsKey(exchange) &&
            holidayCache.get(exchange).containsKey(year)) {
            return holidayCache.get(exchange).get(year).getOrDefault(date, "Unknown Holiday");
        }

        return "Unknown Holiday";
    }

    /**
     * Save holidays to local JSON file
     */
    private void saveToLocalFile(String exchange, int year, Map<LocalDate, String> holidays) {
        try {
            JSONObject root = loadOrCreateFileStructure();

            // Ensure exchange object exists
            if (!root.has(exchange)) {
                root.put(exchange, new JSONObject());
            }
            JSONObject exchangeData = root.getJSONObject(exchange);

            // Create year data
            JSONObject yearData = new JSONObject();
            for (Map.Entry<LocalDate, String> entry : holidays.entrySet()) {
                JSONObject holidayInfo = new JSONObject();
                holidayInfo.put("name", entry.getValue());
                holidayInfo.put("early_close", JSONObject.NULL);
                yearData.put(entry.getKey().toString(), holidayInfo);
            }

            exchangeData.put(String.valueOf(year), yearData);

            // Write to file
            Files.writeString(Paths.get(HOLIDAYS_FILE_PATH), root.toString(2));
            log.info("Saved holidays to local file: {} {}", exchange, year);

        } catch (Exception e) {
            log.warn("Failed to save holidays to local file: {}", e.getMessage());
        }
    }

    /**
     * Load holidays from local JSON file
     */
    private Map<LocalDate, String> loadFromLocalFile(String exchange, int year) throws Exception {
        if (!Files.exists(Paths.get(HOLIDAYS_FILE_PATH))) {
            // Try loading from resources as initial seed
            return loadFromResource(exchange, year);
        }

        String json = Files.readString(Paths.get(HOLIDAYS_FILE_PATH));
        JSONObject root = new JSONObject(json);
        JSONObject exchangeData = root.getJSONObject(exchange);
        JSONObject yearData = exchangeData.getJSONObject(String.valueOf(year));

        Map<LocalDate, String> holidays = new HashMap<>();
        for (String dateStr : yearData.keySet()) {
            LocalDate date = LocalDate.parse(dateStr);
            JSONObject holidayInfo = yearData.getJSONObject(dateStr);
            String name = holidayInfo.getString("name");
            holidays.put(date, name);
        }

        return holidays;
    }

    /**
     * Load existing file structure or create new one
     */
    private JSONObject loadOrCreateFileStructure() throws IOException {
        if (Files.exists(Paths.get(HOLIDAYS_FILE_PATH))) {
            String json = Files.readString(Paths.get(HOLIDAYS_FILE_PATH));
            return new JSONObject(json);
        }
        return new JSONObject();
    }
}
