package com.dotstar.dstrader.portfolio.utils;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

public class HTTPPost {
    private final Properties properties;

    public HTTPPost() throws IOException {
        properties = new Properties();
        InputStream in = new FileInputStream("familyfund.properties");
        properties.load(in);
    }

    public void sendPost(String code, String json) throws IOException {
        String base_url = properties.getProperty("familyfund.portfolios_url");
        String path = properties.getProperty("familyfund.url_path");
        URL url = new URL(base_url + code + path);

        URLConnection con = url.openConnection();
        HttpURLConnection http = (HttpURLConnection)con;
        http.setRequestMethod("POST"); // PUT is another valid option
        http.setDoOutput(true);

        byte[] out = json.getBytes(StandardCharsets.UTF_8);
        int length = out.length;
        http.setFixedLengthStreamingMode(length);
        http.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        http.connect();
        try(OutputStream os = http.getOutputStream()) {
            os.write(out);
        }
    }
}
