package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Bar;
import lombok.Getter;
import lombok.Setter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

public class PriceCache {
    private static final String CACHE_FILE = "defPriceCache.json";
    private static String cacheFileName;

    public enum PriceType {
        PRICE_DEFAULT(),
        PRICE_LOW(),
        PRICE_HIGH(),
        PRICE_CLOSE(),
        PRICE_OPEN()
    }

    private static final Logger log = LogManager.getLogger("PriceCache");
    private final Set<String> priceCacheFetched = new HashSet<>();
    private final SortedMap<String, Map<String, Bar>> priceCache;

    @Getter @Setter private transient boolean quiet = false;

    private static PriceCache main;

    public static PriceCache mainCache() {
        if (main == null) {
            main = new PriceCache();
            try {
                loadCache(CACHE_FILE);
            } catch (Exception e) {
                log.warn("Could not load the cache, proceeding with an empty cache");
            }
        }
        return main;
    }
    public static PriceCache testCache() {
        return new PriceCache();
    }


    private PriceCache() {
        priceCache = new TreeMap<>();
    }

    public synchronized boolean hasCachedPrices(String symbol, LocalDateTime start, LocalDateTime end) {
        String key = getCacheKey(symbol, start, end);
        if (priceCacheFetched.contains(key)) {
            return true;
        }
        // loop through all keys and see if any of them contain the symbol
        long days = ChronoUnit.DAYS.between(start, end);
        int errors = hasDataFor(symbol, start, days);
        if (errors > 0) {
            log.debug("Has cache " + key + " " + priceCacheFetched.contains(key));
            log.debug("Has data for " + symbol + " " + start + " " + end + " errors = " + errors);
        }
        return errors == 0;
    }

    public synchronized void setCachedPrices(String symbol, LocalDateTime start, LocalDateTime end) {
        String key = getCacheKey(symbol, start, end);
        log.debug("Set cache " + key);
        priceCacheFetched.add(key);
    }

    public void unsetCachedPrices(String symbol, LocalDateTime start, LocalDateTime end) {
        String key = getCacheKey(symbol, start, end);
        log.debug("Unset cache " + key);
        priceCacheFetched.remove(key);
    }
    public void unsetCachedPrices(String symbol) {
        priceCacheFetched.forEach(key -> {
            if (key.startsWith(symbol)) {
                priceCacheFetched.remove(key);
            }
        });
    }

    public String getCacheKey(String symbol, LocalDateTime start, LocalDateTime end) {
        return symbol +
                "|start=" + start.format(PortfolioUtils.dateNumbersOnlyFormatter) +
                "|end=" + end.format(PortfolioUtils.dateNumbersOnlyFormatter);
    }

    private String dateKey(LocalDateTime date) {
        return date.format(PortfolioUtils.dateDashFormatter); // as we are requesting day (no time)
    }
    private LocalDateTime toDate(String dateKey) {
        return LocalDate.parse(dateKey, PortfolioUtils.dateDashFormatter).atTime(0,0);
    }

    @NotNull
    private String getSymbolKey(String symbol) {
        return symbol;
    }

    public void put(String symbol, LocalDateTime date, Bar bar) {
        Map<String, Bar> symbolPrices = priceCache.computeIfAbsent(dateKey(date), k -> new HashMap<>());
        symbolPrices.put(getSymbolKey(symbol), bar);
    }

    public Double get(LocalDateTime date, String symbol) {
        return get(date, symbol, PriceType.PRICE_DEFAULT);
    }

    public Double get(LocalDateTime date, String symbol, PriceType type) {
        Map<String, Bar> symbolPrices = priceCache.get(dateKey(date));
        Double price = null;
        if (symbolPrices != null) {
            Bar bar = symbolPrices.get(getSymbolKey(symbol));
            price = getBarPrice(type, bar);
        }
        if (price == null && !quiet) {
            log.error("[get] No prices for date = " + date + ", symbol = " + symbol + ", type = " + type);
        }
        return price;
    }

    private Double getBarPrice(PriceType type, Bar bar) {
        if (bar == null) return null;
        if (type == null) return null;
        double price;
        switch (type) {
            case PRICE_CLOSE, PRICE_DEFAULT -> price = bar.close();
            case PRICE_HIGH -> price = bar.high();
            case PRICE_LOW -> price = bar.low();
            case PRICE_OPEN -> price = bar.open();
            default -> {
                return null;
            }
        }
        return price;
    }

    public int getHistorySize(String symbol, LocalDateTime startDate, LocalDateTime endDate) {
        int count = 0;
        for (Map.Entry<String, Map<String, Bar>> entry : priceCache.entrySet()) {
            LocalDateTime localDate = toDate(entry.getKey());
            Map<String, Bar> symbolPrice = entry.getValue();
            if (!localDate.isBefore(startDate) && !localDate.isAfter(endDate) &&
                    symbolPrice.get(getSymbolKey(symbol)) != null) {
                count++;
            }
        }
        return count;
    }

    public boolean hasDataFor(LocalDateTime today) {
        return priceCache.containsKey(dateKey(today));
    }

    public int hasDataFor(String symbol, LocalDateTime start, long days) {
        int errors = 0;
        int noPriceFor = 0;
        LocalDateTime date = null;
        LocalDateTime foundDate = null;
        String symbolKey = getSymbolKey(symbol);

        for (Map.Entry<String, Map<String, Bar>> entry : priceCache.entrySet()) {
            date = toDate(entry.getKey());
            Map<String, Bar> symbolPrices = entry.getValue();

            // check if (date, date + 1 day) overlaps the range (start, start + days)
            // (StartA <= EndB)  and  (EndA >= StartB)
            if (!date.isAfter(start.plusDays(days)) && !date.plusDays(1).isBefore(start)) {
                Double price = getBarPrice(PriceType.PRICE_DEFAULT, symbolPrices.get(symbolKey));

                if (price == null || price == 0) {
                    noPriceFor++;
                } else {
                    foundDate = date;
                    // TODO test noPriceFor
                    if (noPriceFor > 3) {
                        log.error(symbolKey + " does not have price for " + noPriceFor + " days by " + date.format(PortfolioUtils.dateDashFormatter));
                        errors++;
                    }
                    noPriceFor = 0;
                }
            }
        }
        // TODO test noPriceFor
        if (noPriceFor > 3 || foundDate == null) {
            if (foundDate == null) {
                foundDate = start;
            }

            log.error(symbolKey + " does not have price for " + noPriceFor + " days by " + foundDate.format(PortfolioUtils.dateDashFormatter));
            errors++;
        }
        return errors;
    }

    public String jsonStringPriceCache() {
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
        return gson.toJson(this);
    }

    public void saveCache(String fileName) throws IOException, URISyntaxException {
        String content = jsonStringPriceCache();
        PortfolioUtils.writeToOut(fileName, content, true);
        log.info("PriceCache saved to " + fileName);
    }

    public static PriceCache loadCache(String fileName) throws IOException, URISyntaxException {
        cacheFileName = fileName;
        main = PortfolioUtils.loadJsonFromOut(fileName, PriceCache.class);
        log.info("PriceCache loaded from " + fileName);
        return main;
    }

    public int size() {
        return priceCache.size();
    }

    public void clear() {
        priceCache.clear();
        priceCacheFetched.clear();
    }

    public void save() throws IOException, URISyntaxException {
        saveCache(cacheFileName);
    }

    // on destroy, save cache
    public void close() {
        try {
            saveCache(cacheFileName);
        } catch (IOException | URISyntaxException e) {
            e.printStackTrace();
        }
    }

}