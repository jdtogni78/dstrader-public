package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.SimpleWrapper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.apache.log4j.Logger;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.function.BooleanSupplier;

import static java.lang.Thread.sleep;

public class PortfolioUtils {
    static Logger log = Logger.getLogger(PortfolioUtils.class.getName());

    public static final DateTimeFormatter dateDashFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    public static final DateTimeFormatter dateNumbersOnlyFormatter = DateTimeFormatter.ofPattern("yyyyMMdd");
    public static final DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd  HH:mm:ss");
    private static int timeout = 30*1000;
    private static int retries = 3;

    public static void setTimeout(int timeout) {
        PortfolioUtils.timeout = timeout;
    }

    public static void setRetries(int retries) {
        PortfolioUtils.retries = retries;
    }

    public static void waitAndRetry(BooleanSupplier cond, RunnableWithException start) throws Exception {
        int r = retries;
        while (r > 0 && !cond.getAsBoolean()) {
            start.runEx();
            waitResponse(() -> {return cond.getAsBoolean();}, timeout);
            r--;
        }
    }

    public static void waitResponse(BooleanSupplier cond, int timeout) {
        if (!SimpleWrapper.mainClient().isConnected()) {
            log.debug("waitResponse client is not connected!");
            return;
        }

        int count=0;
        int wait=100;
        while (!cond.getAsBoolean() && timeout>0) {
            try {
                sleep(wait);
                Thread.yield();

                if (count++ % 10 == 0) {
                    log.debug("waitResponse retry " + timeout);
                }
            } catch (InterruptedException e) {
                e.printStackTrace();
            } finally {
                timeout -= wait;
            }
        }

//        Thread t = new Thread(() -> {
//            log.debug("waitResponse");
//            while (cond.getAsBoolean()) {
//                try {
//                    Thread.yield();
//                    sleep(100);
////                    log.debug("... retry "+timeout);
//                } catch (InterruptedException e) {
//                    e.printStackTrace();
//                }
//            }
//        });
//        t.start();
//        try {
//            t.join(timeout);
//        } catch (InterruptedException e) {
//            e.printStackTrace();
//        }
    }

    public static void exportAsJSONToOut(String fileName, Object object) throws Exception {
        System.out.println("exportAsJSONToOut(" + fileName + ")");
        String content = PortfolioUtils.jsonString(object);
        PortfolioUtils.writeToOut(fileName, content, true);
    }

    public static String jsonString(Object object) {
        Gson gson = new GsonBuilder().serializeNulls().create();
        return gson.toJson(object);
    }

    public static <T> T loadJsonFromOut(String fileName, Class<T> myClass) throws Exception {
        return loadJson(outPath(fileName).toFile(), myClass);
    }

    public static <T> T loadJsonFromResource(String fileName, Class<T> myClass) throws Exception {
        URL resource = myClass.getClassLoader().getResource(fileName);
        if (resource == null) {
//            log.debug("resource = " + resource.getPath());
            throw new Exception("file not found! "+fileName);
        } else {
            File file = new File(resource.toURI());

            return loadJson(file, myClass);
        }
    }

    private static <T> T loadJson(File file, Class<T> myClass) throws IOException {
        Gson gson = new Gson();
        Reader reader = new FileReader(file);
        T object = gson.fromJson(reader, myClass);
        reader.close();
        return object;
    }


    public static void writeToOut(String fileName, String content, boolean overwrite) throws Exception {
        Path newFile = outPath(fileName);
        if (Files.exists(newFile)) {
            if (!overwrite) {
                throw new Exception("File exists " + newFile.toAbsolutePath());
            }
        }
        Files.write(newFile, Collections.singleton(content));
    }

    public static String resourcePath(String filename) throws URISyntaxException {
        URI uri = PortfolioUtils.class.getResource("/").toURI();
        String path = Paths.get(uri).toString() + File.separator + filename;
        log.debug("path = " + path);
        return path;
    }

    public static Path outPath(String filename) throws IOException, URISyntaxException {
        Path newFolder = new File(resourcePath("out")).toPath();
        if (!Files.exists(newFolder)) {
            Files.createDirectories(newFolder);
        }
        Path newFile = Paths.get(newFolder.toFile().getAbsolutePath(), filename);
        return newFile;
    }
}
