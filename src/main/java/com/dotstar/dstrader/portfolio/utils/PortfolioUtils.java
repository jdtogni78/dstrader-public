package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.exceptions.RunnableException;
import com.dotstar.dstrader.portfolio.model.RunnableWithException;
import com.dotstar.dstrader.portfolio.utils.json.LocalDateAdapter;
import com.dotstar.dstrader.portfolio.utils.json.LocalDateTimeAdapter;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ib.client.Contract;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.*;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import static java.lang.Thread.sleep;

public class PortfolioUtils {
    static Logger log = LogManager.getLogger("PortfolioUtils");

    public static final DateTimeFormatter dateNumbersOnlyFormatter  = DateTimeFormatter.ofPattern("yyyyMMdd");
    public static final DateTimeFormatter dateTimeFormatter         = DateTimeFormatter.ofPattern("yyyyMMdd HH:mm:ss");
    public static final DateTimeFormatter dateTimeFormatterB        = DateTimeFormatter.ofPattern("yyyyMMdd  HH:mm:ss");
    public static final DateTimeFormatter dateDashFormatter         = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    public static final DateTimeFormatter dateTimeDashFormatter     = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter timeFormatter             = DateTimeFormatter.ofPattern("HH:mm");
    public static final DateTimeFormatter timeSecFormatter             = DateTimeFormatter.ofPattern("HH:mm:ss");
    public static final DateTimeFormatter dateTimeIsoFormatter      = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    //    private static DecimalFormat df2 = new DecimalFormat("#.##");
    public static NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "US"));
    public static NumberFormat numberFormat = NumberFormat.getNumberInstance(new Locale("en", "US"));
    public static NumberFormat percentFormat = NumberFormat.getPercentInstance();

    static {
        percentFormat.setMinimumFractionDigits(1);
    }

    private static int timeout = 30*1000;
    private static int retries = 3;

    public static void setTimeout(int timeout) {
        PortfolioUtils.timeout = timeout;
    }

    public static void setRetries(int retries) {
        PortfolioUtils.retries = retries;
    }

    public static void waitAndRetry(IBWrapper ib, BooleanSupplier cond, RunnableWithException start, int timeout,
                                    int retries)
            throws RunnableException {
        int r = retries;
        if (timeout == 0) {
            timeout = PortfolioUtils.timeout;
        }
        while (r > 0 && !cond.getAsBoolean()) {
            try {
                start.runEx();
            } catch (RunnableException e) {
                if (r == 1) {
                    throw e;
                }
                log.warn(e);
                log.warn("Will retry despite exception");
                ib.reconnect();
            }
            waitResponse(() -> {return cond.getAsBoolean();}, timeout);
            r--;
        }
    }

    public static void waitAndRetry(IBWrapper ib, BooleanSupplier cond, RunnableWithException start, int timeout)
            throws RunnableException {
        waitAndRetry(ib, cond, start, timeout, retries);
    }

    public static void waitAndRetry(IBWrapper ib, BooleanSupplier cond, RunnableWithException start)
            throws RunnableException {
        waitAndRetry(ib, cond, start, 0);
    }

    public static void waitResponse(BooleanSupplier cond, int timeout) {
        int count=0;
        int wait=100;
        while (!cond.getAsBoolean() && timeout>0) {
            try {
                sleep(wait);
                Thread.yield();

                if (count++ % 10 == 0) {
                    log.trace("waitResponse retry " + timeout);
                }
            } catch (InterruptedException e) {
                e.printStackTrace();
            } finally {
                timeout -= wait;
            }
        }
    }

    public static void exportAsJSONToOut(String fileName, Object object) throws IOException, URISyntaxException {
        String content = PortfolioUtils.jsonPrettyString(object);
        PortfolioUtils.writeToOut(fileName, content, true);
    }

    public static void exportAsJSONtoFile(String fileName, Object object) throws IOException {
        String content = PortfolioUtils.jsonPrettyString(object);
        PortfolioUtils.write(fileName, content, true);
    }

    public static String jsonString(Object object) {
        Gson gson = new GsonBuilder()
                .serializeNulls()
                .registerTypeAdapter(LocalDate.class, new LocalDateAdapter())
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
                .create();
        return gson.toJson(object);
    }

    public static String jsonPrettyString(Object object) {
        Gson gson = new GsonBuilder()
                .serializeNulls()
                .setPrettyPrinting()
                .registerTypeAdapter(LocalDate.class, new LocalDateAdapter())
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
                .create();
        return gson.toJson(object);
    }

    public static <T> T loadJsonFromOut(String fileName, Class<T> myClass) throws IOException, URISyntaxException {
        return loadJson(outPath(fileName).toFile(), myClass);
    }

    public static <T> T loadJsonFromFile(String fileName, Class<T> myClass) throws IOException {
        File file = new File(fileName);
        if (!file.exists()) {
//            log.debug("resource = " + resource.getPath());
            throw new FileNotFoundException("file not found: " + file.getAbsolutePath());
        } else {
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

    public static <T> T loadJsonString(String str, Class<T> myClass) throws IOException {
        Gson gson = new Gson();
        Reader reader = new StringReader(str);
        T object = gson.fromJson(reader, myClass);
        reader.close();
        return object;
    }

    public static String loadFromFile(String fileName) throws IOException {
        File file = new File(fileName);
        if (!file.exists()) {
            throw new FileNotFoundException("file not found: " + file.getAbsolutePath());
        } else {
            return Files.readString(file.toPath());
        }
    }

    private static void write(String fileName, String content, boolean overwrite) throws IOException {
        Path newFile = Path.of(fileName);
        if (Files.exists(newFile)) {
            if (!overwrite) {
                throw new FileAlreadyExistsException("File exists " + newFile.toAbsolutePath());
            }
        }
        Files.write(newFile, Collections.singleton(content));
    }

    public static void writeToOut(String fileName, String content, boolean overwrite) throws IOException, URISyntaxException {
        Path newFile = outPath(fileName);
        write(newFile.toFile().getAbsolutePath(), content, overwrite);
    }

    public static String resourcePath(String filename) throws URISyntaxException {
        URI uri = PortfolioUtils.class.getResource("/").toURI();
        String path = Paths.get(uri) + File.separator + filename;
        log.debug("path = " + path);
        return path;
    }

    public static Path outPath(String filename) throws IOException {
        Path newFolder = new File("out/").toPath();
        if (!Files.exists(newFolder)) {
            Files.createDirectories(newFolder);
        }
        Path newFile = Paths.get(newFolder.toFile().getAbsolutePath(), filename);
        return newFile;
    }

    public static String contractString(Contract contract) {
        if (contract != null)
            return contract.symbol()+", "+contract.secType()+" @ "+contract.exchange();
        else
            return "(NULL CONTRACT)";
    }
}
