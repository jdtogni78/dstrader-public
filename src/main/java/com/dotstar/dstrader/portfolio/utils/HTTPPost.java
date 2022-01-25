package com.dotstar.dstrader.portfolio.utils;

import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.HttpClientBuilder;

import java.io.*;
import java.net.*;
import java.util.Properties;

public class HTTPPost {
    private final Properties properties;

    public HTTPPost() throws IOException {
        properties = new Properties();
        InputStream in = new FileInputStream("familyfund.properties");
        properties.load(in);
    }

    public void sendPost(String code, String json) throws IOException, URISyntaxException {
        String base_url = properties.getProperty("familyfund.portfolios_url");
        String path = properties.getProperty("familyfund.url_path");
        URI uri = new URI(base_url + code + path);
        System.out.println("url = " + uri);

        StringEntity entity = new StringEntity(json, ContentType.APPLICATION_JSON);

        HttpClient httpClient = HttpClientBuilder.create().build();
        HttpPost request = new HttpPost(uri);
        request.setEntity(entity);

        HttpResponse response = httpClient.execute(request);
        System.out.println(response.getStatusLine().getStatusCode());
        System.out.println(response.getStatusLine());
    }
}
