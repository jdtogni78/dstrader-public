package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.utils.json.LocalDateAdapter;
import com.dotstar.dstrader.portfolio.utils.json.LocalDateTimeAdapter;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Tests for JSON adapters: LocalDateAdapter and LocalDateTimeAdapter.
 */
@Test
public class TestJsonAdapters {

    // ==================== LocalDateAdapter Tests ====================

    @Test
    public void testLocalDateAdapter_WriteNonNull() throws IOException {
        LocalDateAdapter adapter = new LocalDateAdapter();
        StringWriter sw = new StringWriter();
        JsonWriter writer = new JsonWriter(sw);

        LocalDate date = LocalDate.of(2025, 6, 15);
        adapter.write(writer, date);
        writer.close();

        Assert.assertEquals(sw.toString(), "\"2025-06-15\"");
    }

    @Test
    public void testLocalDateAdapter_WriteNull() throws IOException {
        LocalDateAdapter adapter = new LocalDateAdapter();
        StringWriter sw = new StringWriter();
        JsonWriter writer = new JsonWriter(sw);

        adapter.write(writer, null);
        writer.close();

        Assert.assertEquals(sw.toString(), "null");
    }

    @Test
    public void testLocalDateAdapter_ReadNonNull() throws IOException {
        LocalDateAdapter adapter = new LocalDateAdapter();
        StringReader sr = new StringReader("\"2025-12-25\"");
        JsonReader reader = new JsonReader(sr);

        LocalDate result = adapter.read(reader);

        Assert.assertEquals(result, LocalDate.of(2025, 12, 25));
    }

    @Test
    public void testLocalDateAdapter_ReadNull() throws IOException {
        LocalDateAdapter adapter = new LocalDateAdapter();
        StringReader sr = new StringReader("null");
        JsonReader reader = new JsonReader(sr);

        LocalDate result = adapter.read(reader);

        Assert.assertNull(result);
    }

    @Test
    public void testLocalDateAdapter_WithGson() {
        Gson gson = new GsonBuilder()
            .registerTypeAdapter(LocalDate.class, new LocalDateAdapter())
            .create();

        LocalDate date = LocalDate.of(2025, 1, 20);
        String json = gson.toJson(date);
        Assert.assertEquals(json, "\"2025-01-20\"");

        LocalDate parsed = gson.fromJson("\"2025-01-20\"", LocalDate.class);
        Assert.assertEquals(parsed, date);
    }

    // ==================== LocalDateTimeAdapter Tests ====================

    @Test
    public void testLocalDateTimeAdapter_WriteNonNull() throws IOException {
        LocalDateTimeAdapter adapter = new LocalDateTimeAdapter();
        StringWriter sw = new StringWriter();
        JsonWriter writer = new JsonWriter(sw);

        LocalDateTime dateTime = LocalDateTime.of(2025, 6, 15, 14, 30, 45);
        adapter.write(writer, dateTime);
        writer.close();

        Assert.assertEquals(sw.toString(), "\"2025-06-15T14:30:45\"");
    }

    @Test
    public void testLocalDateTimeAdapter_WriteNull() throws IOException {
        LocalDateTimeAdapter adapter = new LocalDateTimeAdapter();
        StringWriter sw = new StringWriter();
        JsonWriter writer = new JsonWriter(sw);

        adapter.write(writer, null);
        writer.close();

        Assert.assertEquals(sw.toString(), "null");
    }

    @Test
    public void testLocalDateTimeAdapter_ReadNonNull() throws IOException {
        LocalDateTimeAdapter adapter = new LocalDateTimeAdapter();
        StringReader sr = new StringReader("\"2025-12-25T09:15:30\"");
        JsonReader reader = new JsonReader(sr);

        LocalDateTime result = adapter.read(reader);

        Assert.assertEquals(result, LocalDateTime.of(2025, 12, 25, 9, 15, 30));
    }

    @Test
    public void testLocalDateTimeAdapter_ReadNull() throws IOException {
        LocalDateTimeAdapter adapter = new LocalDateTimeAdapter();
        StringReader sr = new StringReader("null");
        JsonReader reader = new JsonReader(sr);

        LocalDateTime result = adapter.read(reader);

        Assert.assertNull(result);
    }

    @Test
    public void testLocalDateTimeAdapter_WithGson() {
        Gson gson = new GsonBuilder()
            .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
            .create();

        LocalDateTime dateTime = LocalDateTime.of(2025, 7, 4, 12, 0, 0);
        String json = gson.toJson(dateTime);
        Assert.assertEquals(json, "\"2025-07-04T12:00:00\"");

        LocalDateTime parsed = gson.fromJson("\"2025-07-04T12:00:00\"", LocalDateTime.class);
        Assert.assertEquals(parsed, dateTime);
    }

    @Test
    public void testLocalDateTimeAdapter_WithNanos() throws IOException {
        LocalDateTimeAdapter adapter = new LocalDateTimeAdapter();
        StringWriter sw = new StringWriter();
        JsonWriter writer = new JsonWriter(sw);

        LocalDateTime dateTime = LocalDateTime.of(2025, 3, 1, 8, 45, 30, 123456789);
        adapter.write(writer, dateTime);
        writer.close();

        // ISO_LOCAL_DATE_TIME includes nanos
        String result = sw.toString();
        Assert.assertTrue(result.contains("2025-03-01T08:45:30"));
    }
}
