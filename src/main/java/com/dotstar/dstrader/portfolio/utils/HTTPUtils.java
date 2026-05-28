package com.dotstar.dstrader.portfolio.utils;

import org.apache.http.HttpMessage;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.util.EntityUtils;

import java.io.*;
import java.lang.reflect.Array;
import java.net.*;
import java.util.Arrays;
import java.util.Properties;

public class HTTPUtils {
    static public final Properties properties = new Properties();

    public HTTPUtils() throws IOException {
        if (properties.isEmpty()) {
            reload();
        }
    }

    public static void reload() throws IOException {
        InputStream in = new FileInputStream("familyfund.properties");
        properties.clear();
        properties.load(in);
    }

    /**
     * Bearer token for the auth:sanctum-protected FamilyFund API (#82). The
     * FF_API_TOKEN env var wins so the secret stays out of committed config;
     * familyfund.api_token in the properties file is a fallback only.
     */
    static String authToken() {
        String token = System.getenv("FF_API_TOKEN");
        if (token == null || token.isEmpty()) {
            token = properties.getProperty("familyfund.api_token", "");
        }
        return token == null ? "" : token;
    }

    private static void addAuth(HttpMessage request) {
        String token = authToken();
        if (!token.isEmpty()) {
            request.addHeader("Authorization", "Bearer " + token);
        }
    }

    public void sendPost(String json, String mode) throws IOException, URISyntaxException {
        String base_url = properties.getProperty("familyfund." + mode + "_url");
        URI uri = new URI(base_url);
        System.out.println("url = " + uri);

        StringEntity entity = new StringEntity(json, ContentType.APPLICATION_JSON);

        HttpClient httpClient = HttpClientBuilder.create().build();
        HttpPost request = new HttpPost(uri);
        request.addHeader("Accept", "application/json");
        addAuth(request);
        request.setEntity(entity);

        HttpResponse response = httpClient.execute(request);
        int statusCode = response.getStatusLine().getStatusCode();
        String content = EntityUtils.toString(response.getEntity());
        System.out.println(statusCode);
        System.out.println(response.getStatusLine());
        System.out.println(content);

        // A 2xx is the only proof FamilyFund actually accepted the update. Any
        // other status (validation error, 5xx, auth, etc.) means the data did
        // NOT land -- throw so the daily run is marked "Failed" and the asset
        // report email captures the issue instead of falsely reporting success.
        if (statusCode < 200 || statusCode >= 300) {
            throw new IOException("FamilyFund update FAILED (" + mode + "): HTTP " + statusCode
                    + " at " + uri + " -> " + content);
        }
    }

    public <T> T sendGet(String mode, String accountName, Class<T> myClass) throws IOException, URISyntaxException {
        String baseUrl = properties.getProperty("familyfund." + mode + "_url");
        URI uri = new URI(baseUrl + accountName);
        System.out.println("url = " + uri);

        HttpClient httpClient = HttpClientBuilder.create().build();
        HttpGet request = new HttpGet(uri);
        request.addHeader("Accept", "application/json");
        addAuth(request);

        HttpResponse response = httpClient.execute(request);
        String content = EntityUtils.toString(response.getEntity());
        System.out.println(response.getStatusLine().getStatusCode());
        System.out.println(response.getStatusLine());
        System.out.println(content);
        return PortfolioUtils.loadJsonString(content, myClass);
    }

    public <T> T sendGetJson(String mode, String queryParams, Class<T> myClass) throws IOException, URISyntaxException {
        String baseUrl = properties.getProperty("familyfund." + mode + "_url");
        String fullUrl = queryParams != null && !queryParams.isEmpty() ? baseUrl + "?" + queryParams : baseUrl;
        URI uri = new URI(fullUrl);
        System.out.println("url = " + uri);

        HttpClient httpClient = HttpClientBuilder.create().build();
        HttpGet request = new HttpGet(uri);
        request.addHeader("Accept", "application/json");
        addAuth(request);

        HttpResponse response = httpClient.execute(request);
        String content = EntityUtils.toString(response.getEntity());
        System.out.println(response.getStatusLine().getStatusCode());
        System.out.println(response.getStatusLine());
        System.out.println(content);
        return PortfolioUtils.loadJsonString(content, myClass);
    }
}
