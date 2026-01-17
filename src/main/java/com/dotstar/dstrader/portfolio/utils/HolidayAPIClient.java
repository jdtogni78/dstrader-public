package com.dotstar.dstrader.portfolio.utils;

import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.json.JSONObject;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public class HolidayAPIClient {
    private static final String BASE_URL = getBaseUrl();
    private static final int CONNECT_TIMEOUT = 5000;  // 5 seconds
    private static final int READ_TIMEOUT = 10000;     // 10 seconds

    private static String getBaseUrl() {
        try {
            Properties props = new Properties();
            InputStream in = new FileInputStream("familyfund.properties");
            props.load(in);
            in.close();

            // Extract base URL from one of the existing properties
            String priceUrl = props.getProperty("familyfund.price_url", "http://localhost:3000/api/");
            // Get base URL (http://localhost:3000)
            int apiIndex = priceUrl.indexOf("/api/");
            if (apiIndex > 0) {
                return priceUrl.substring(0, apiIndex);
            }
            return "http://localhost:3000";
        } catch (IOException e) {
            return "http://localhost:3000";
        }
    }

    public static Map<LocalDate, String> fetchHolidays(String exchange, int year) throws IOException {
        String url = String.format("%s/api/exchange_holidays/%s/%d", BASE_URL, exchange, year);

        try (CloseableHttpClient client = HttpClients.createDefault()) {
            HttpGet request = new HttpGet(url);
            request.setHeader("Accept", "application/json");

            String response = client.execute(request, httpResponse ->
                EntityUtils.toString(httpResponse.getEntity()));

            return parseResponse(response);
        }
    }

    private static Map<LocalDate, String> parseResponse(String json) {
        JSONObject root = new JSONObject(json);
        JSONObject holidays = root.getJSONObject("holidays");

        Map<LocalDate, String> result = new HashMap<>();
        for (String dateStr : holidays.keySet()) {
            LocalDate date = LocalDate.parse(dateStr);
            JSONObject holidayData = holidays.getJSONObject(dateStr);
            String name = holidayData.getString("name");
            result.put(date, name);
        }

        return result;
    }
}
