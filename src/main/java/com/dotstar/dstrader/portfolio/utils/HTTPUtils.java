package com.dotstar.dstrader.portfolio.utils;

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

    public void sendPost(String json, String mode) throws IOException, URISyntaxException {
        String base_url = properties.getProperty("familyfund." + mode + "_url");
        URI uri = new URI(base_url);
        System.out.println("url = " + uri);

        StringEntity entity = new StringEntity(json, ContentType.APPLICATION_JSON);

        HttpClient httpClient = HttpClientBuilder.create().build();
        HttpPost request = new HttpPost(uri);
        request.addHeader("Accept", "application/json");
        request.setEntity(entity);

        HttpResponse response = httpClient.execute(request);
        String content = EntityUtils.toString(response.getEntity());
        System.out.println(response.getStatusLine().getStatusCode());
        System.out.println(response.getStatusLine());
        System.out.println(content);
    }

    public <T> T sendGet(String mode, String accountName, Class<T> myClass) throws IOException, URISyntaxException {
        String baseUrl = properties.getProperty("familyfund." + mode + "_url");
        URI uri = new URI(baseUrl + accountName);
        System.out.println("url = " + uri);

        HttpClient httpClient = HttpClientBuilder.create().build();
        HttpGet request = new HttpGet(uri);
        request.addHeader("Accept", "application/json");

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

        HttpResponse response = httpClient.execute(request);
        String content = EntityUtils.toString(response.getEntity());
        System.out.println(response.getStatusLine().getStatusCode());
        System.out.println(response.getStatusLine());
        System.out.println(content);
        return PortfolioUtils.loadJsonString(content, myClass);
    }
}
