package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Bar;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

public class PriceCache {
    private static Logger log = LogManager.getLogger("PriceCache");
    private final Set<String> priceCacheFetched = new HashSet<String>();
    private SortedMap<String, Map<String, Double>> priceCache;

    private static PriceCache main;

    public static PriceCache mainCache() {
        if (main == null) {
            main = new PriceCache();
        }
        return main;
    }

    private PriceCache() {
        priceCache = new TreeMap<>();
    }

    public synchronized boolean hasCachedPrices(String symbol, LocalDateTime start, LocalDateTime end) {
        String key = getCacheKey(symbol, start, end);
        log.debug("Has cache " + key + " " + priceCacheFetched.contains(key));
        return priceCacheFetched.contains(key);
    }

    public synchronized void setCachedPrices(String symbol, LocalDateTime start, LocalDateTime end) {
        String key = getCacheKey(symbol, start, end);
        log.debug("Add cache " + key);
        priceCacheFetched.add(key);
    }

    public void unsetCachedPrices(String symbol, LocalDateTime start, LocalDateTime end) {
        String key = getCacheKey(symbol, start, end);
        log.debug("unset cache " + key);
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

    public void put(String symbol, LocalDateTime date, Bar bar) {
        Map<String, Double> prices = priceCache.computeIfAbsent(dateKey(date), k -> new HashMap<>());
        prices.put(symbol, bar.close());
    }

    public Double get(LocalDateTime date, String symbol) {
        Map<String, Double> prices = priceCache.get(dateKey(date));
        Double price = null;
        if (prices != null) {
            price = prices.get(symbol);
        }
        return price;
    }

    public boolean hasDataFor(LocalDateTime today) {
        return priceCache.containsKey(dateKey(today));
    }

    public int hasDataFor(String symbol, LocalDateTime start, int days) {
        int errors = 0;
        int noPriceFor = 0;
        LocalDateTime date = null;
        LocalDateTime foundDate = null;
        for (Map.Entry<String, Map<String, Double>> entry : priceCache.entrySet()) {
            date = toDate(entry.getKey());
            Map<String, Double> prices = entry.getValue();

            if (!date.isBefore(start) && !date.isAfter(start.plusDays(days))) {
                Double price = prices.get(symbol);

                if (price == null || price == 0) {
                    noPriceFor++;
                } else {
                    foundDate = date;
                    // TODO test noPriceFor
                    if (noPriceFor > 3) {
                        log.error(symbol + " does not have price for " + noPriceFor + " days by " + date.format(PortfolioUtils.dateDashFormatter));
                        errors++;
                    }
                    noPriceFor = 0;
                }
            }
        }
        // TODO test noPriceFor
        if (noPriceFor > 3) {
            if (foundDate == null) {
                foundDate = date;
            }

            log.error(symbol + " does not have price for " + noPriceFor + " days by " + foundDate.format(PortfolioUtils.dateDashFormatter));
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
    }

    public static PriceCache loadCache(String fileName) throws IOException, URISyntaxException {
        main = PortfolioUtils.loadJsonFromOut(fileName, PriceCache.class);
        return main;
    }

    public int size() {
        return priceCache.size();
    }

    public void clear() {
        priceCache.clear();
        priceCacheFetched.clear();
    }

    public int getHistorySize(String symbol, LocalDateTime startDate, LocalDateTime endDate) {
        int count = 0;
        for (Map.Entry<String, Map<String, Double>> entry : priceCache.entrySet()) {
            LocalDateTime localDate = toDate(entry.getKey());
            Map<String, Double> symbolPrice = entry.getValue();
            if (!localDate.isBefore(startDate) && !localDate.isAfter(endDate) && symbolPrice.get(symbol) != null) {
                count++;
            }
        }
        return count;
    }
}