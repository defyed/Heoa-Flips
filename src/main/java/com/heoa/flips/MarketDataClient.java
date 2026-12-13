package com.heoa.flips;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public class MarketDataClient
{
    private static final Logger log = LoggerFactory.getLogger(MarketDataClient.class);
    private static final String API_ROOT = "https://prices.runescape.wiki/api/v2/osrs";
    private static final String USER_AGENT = "Steezy-Flips/0.2.0 (RuneLite market research companion)";
    private final OkHttpClient httpClient;

    @Inject
    public MarketDataClient(OkHttpClient httpClient)
    {
        this.httpClient = httpClient;
    }

    public void fetchLatest(Consumer<Map<Integer, MarketObservation>> onSuccess,
                            Consumer<String> onError)
    {
        Request request = new Request.Builder()
            .url(API_ROOT + "/latest")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build();

        httpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException exception)
            {
                log.debug("OSRS price request failed", exception);
                onError.accept("Market data request failed: " + safeMessage(exception));
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response closeable = response)
                {
                    if (!closeable.isSuccessful() || closeable.body() == null)
                    {
                        onError.accept("Market data service returned HTTP " + closeable.code());
                        return;
                    }

                    JsonObject root = new JsonParser().parse(closeable.body().string()).getAsJsonObject();
                    JsonObject data = root.has("data") && root.get("data").isJsonObject()
                        ? root.getAsJsonObject("data") : root;

                    Map<Integer, MarketObservation> parsed = new LinkedHashMap<>();
                    for (Map.Entry<String, JsonElement> entry : data.entrySet())
                    {
                        if (!entry.getValue().isJsonObject())
                        {
                            continue;
                        }

                        try
                        {
                            int itemId = Integer.parseInt(entry.getKey());
                            JsonObject item = entry.getValue().getAsJsonObject();
                            parsed.put(itemId, new MarketObservation(
                                itemId,
                                readLong(item, "high"),
                                readLong(item, "highTime"),
                                readLong(item, "low"),
                                readLong(item, "lowTime")
                            ));
                        }
                        catch (RuntimeException parseError)
                        {
                            log.debug("Skipping malformed latest-price record for key {}", entry.getKey());
                        }
                    }

                    onSuccess.accept(Collections.unmodifiableMap(parsed));
                }
                catch (RuntimeException parseError)
                {
                    log.debug("Could not parse OSRS latest-price response", parseError);
                    onError.accept("Market data response could not be understood.");
                }
            }
        });
    }

    public void fetchMapping(Consumer<Map<Integer, ItemMetadata>> onSuccess,
                             Consumer<String> onError)
    {
        Request request = new Request.Builder()
            .url(API_ROOT + "/mapping")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build();

        httpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException exception)
            {
                log.debug("OSRS item mapping request failed", exception);
                onError.accept("Item catalogue request failed: " + safeMessage(exception));
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response closeable = response)
                {
                    if (!closeable.isSuccessful() || closeable.body() == null)
                    {
                        onError.accept("Item catalogue service returned HTTP " + closeable.code());
                        return;
                    }

                    JsonElement root = new JsonParser().parse(closeable.body().string());
                    JsonElement rows = root.isJsonObject() && root.getAsJsonObject().has("data")
                        ? root.getAsJsonObject().get("data") : root;

                    if (!rows.isJsonArray())
                    {
                        onError.accept("Item catalogue response had an unexpected format.");
                        return;
                    }

                    Map<Integer, ItemMetadata> parsed = new LinkedHashMap<>();
                    for (JsonElement element : rows.getAsJsonArray())
                    {
                        if (!element.isJsonObject())
                        {
                            continue;
                        }

                        JsonObject item = element.getAsJsonObject();
                        try
                        {
                            int id = item.get("id").getAsInt();
                            String name = item.has("name") && !item.get("name").isJsonNull()
                                ? item.get("name").getAsString() : "Unknown item " + id;
                            Integer limit = item.has("limit") && !item.get("limit").isJsonNull()
                                ? item.get("limit").getAsInt() : null;
                            boolean members = item.has("members") && item.get("members").getAsBoolean();
                            Long value = readLong(item, "value");
                            parsed.put(id, new ItemMetadata(id, name, limit, members, value));
                        }
                        catch (RuntimeException parseError)
                        {
                            log.debug("Skipping malformed item mapping record");
                        }
                    }

                    onSuccess.accept(Collections.unmodifiableMap(parsed));
                }
                catch (RuntimeException parseError)
                {
                    log.debug("Could not parse OSRS item mapping response", parseError);
                    onError.accept("Item catalogue response could not be understood.");
                }
            }
        });
    }

    public void fetchFiveMinuteVolume(Consumer<Map<Integer, MarketVolumeObservation>> onSuccess,
                                      Consumer<String> onError)
    {
        Request request = new Request.Builder()
            .url(API_ROOT + "/5m")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build();

        httpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException exception)
            {
                log.debug("OSRS five-minute volume request failed", exception);
                onError.accept("Market volume request failed: " + safeMessage(exception));
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response closeable = response)
                {
                    if (!closeable.isSuccessful() || closeable.body() == null)
                    {
                        onError.accept("Market volume service returned HTTP " + closeable.code());
                        return;
                    }

                    JsonObject root = new JsonParser().parse(closeable.body().string()).getAsJsonObject();
                    JsonElement dataElement = root.get("data");
                    if (dataElement == null || !dataElement.isJsonObject())
                    {
                        onError.accept("Market volume response had an unexpected format.");
                        return;
                    }

                    Long timestamp = readLong(root, "timestamp");
                    Map<Integer, MarketVolumeObservation> parsed = new LinkedHashMap<>();
                    for (Map.Entry<String, JsonElement> entry : dataElement.getAsJsonObject().entrySet())
                    {
                        if (!entry.getValue().isJsonObject())
                        {
                            continue;
                        }
                        try
                        {
                            int itemId = Integer.parseInt(entry.getKey());
                            JsonObject item = entry.getValue().getAsJsonObject();
                            parsed.put(itemId, new MarketVolumeObservation(
                                itemId,
                                timestamp,
                                readDecimal(item, "avgHighPrice"),
                                readDecimal(item, "avgLowPrice"),
                                readLong(item, "highPriceVolume"),
                                readLong(item, "lowPriceVolume")
                            ));
                        }
                        catch (RuntimeException parseError)
                        {
                            log.debug("Skipping malformed five-minute volume record for key {}", entry.getKey());
                        }
                    }

                    onSuccess.accept(Collections.unmodifiableMap(parsed));
                }
                catch (RuntimeException parseError)
                {
                    log.debug("Could not parse OSRS five-minute volume response", parseError);
                    onError.accept("Market volume response could not be understood.");
                }
            }
        });
    }

    public void fetchOneHourVolume(Consumer<Map<Integer, MarketVolumeObservation>> onSuccess,
                                      Consumer<String> onError)
    {
        Request request = new Request.Builder()
            .url(API_ROOT + "/1h")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build();

        httpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException exception)
            {
                log.debug("OSRS hourly volume request failed", exception);
                onError.accept("Market volume request failed: " + safeMessage(exception));
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response closeable = response)
                {
                    if (!closeable.isSuccessful() || closeable.body() == null)
                    {
                        onError.accept("Market volume service returned HTTP " + closeable.code());
                        return;
                    }

                    JsonObject root = new JsonParser().parse(closeable.body().string()).getAsJsonObject();
                    JsonElement dataElement = root.get("data");
                    if (dataElement == null || !dataElement.isJsonObject())
                    {
                        onError.accept("Market volume response had an unexpected format.");
                        return;
                    }

                    Long timestamp = readLong(root, "timestamp");
                    Map<Integer, MarketVolumeObservation> parsed = new LinkedHashMap<>();
                    for (Map.Entry<String, JsonElement> entry : dataElement.getAsJsonObject().entrySet())
                    {
                        if (!entry.getValue().isJsonObject())
                        {
                            continue;
                        }
                        try
                        {
                            int itemId = Integer.parseInt(entry.getKey());
                            JsonObject item = entry.getValue().getAsJsonObject();
                            parsed.put(itemId, new MarketVolumeObservation(
                                itemId,
                                timestamp,
                                readDecimal(item, "avgHighPrice"),
                                readDecimal(item, "avgLowPrice"),
                                readLong(item, "highPriceVolume"),
                                readLong(item, "lowPriceVolume")
                            ));
                        }
                        catch (RuntimeException parseError)
                        {
                            log.debug("Skipping malformed hourly volume record for key {}", entry.getKey());
                        }
                    }

                    onSuccess.accept(Collections.unmodifiableMap(parsed));
                }
                catch (RuntimeException parseError)
                {
                    log.debug("Could not parse OSRS hourly volume response", parseError);
                    onError.accept("Market volume response could not be understood.");
                }
            }
        });
    }

    public void fetchTimeseries(int itemId, String lookback,
                                Consumer<java.util.List<MarketHistoryPoint>> onSuccess,
                                Consumer<String> onError)
    {
        if (itemId <= 0 || !isSupportedLookback(lookback))
        {
            onError.accept("Choose a valid item and history range.");
            return;
        }

        Request request = new Request.Builder()
            .url(API_ROOT + "/timeseries?id=" + itemId + "&lookback=" + lookback)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build();

        httpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException exception)
            {
                log.debug("OSRS historical price request failed for item {}", itemId, exception);
                onError.accept("Historical price request failed: " + safeMessage(exception));
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response closeable = response)
                {
                    if (!closeable.isSuccessful() || closeable.body() == null)
                    {
                        onError.accept("Historical price service returned HTTP " + closeable.code());
                        return;
                    }

                    JsonObject root = new JsonParser().parse(closeable.body().string()).getAsJsonObject();
                    JsonElement dataElement = root.get("data");
                    if (dataElement == null || !dataElement.isJsonArray())
                    {
                        onError.accept("Historical price response had an unexpected format.");
                        return;
                    }

                    java.util.List<MarketHistoryPoint> points = new java.util.ArrayList<>();
                    for (JsonElement element : dataElement.getAsJsonArray())
                    {
                        if (!element.isJsonObject())
                        {
                            continue;
                        }
                        JsonObject point = element.getAsJsonObject();
                        try
                        {
                            Long timestamp = readLong(point, "timestamp");
                            if (timestamp == null || timestamp < 0L)
                            {
                                continue;
                            }
                            points.add(new MarketHistoryPoint(
                                timestamp,
                                readDecimal(point, "avgHighPrice"),
                                readDecimal(point, "avgLowPrice"),
                                readLong(point, "highPriceVolume"),
                                readLong(point, "lowPriceVolume")
                            ));
                        }
                        catch (RuntimeException parseError)
                        {
                            log.debug("Skipping malformed historical price point for item {}", itemId);
                        }
                    }

                    onSuccess.accept(Collections.unmodifiableList(points));
                }
                catch (RuntimeException parseError)
                {
                    log.debug("Could not parse OSRS historical-price response for item {}", itemId, parseError);
                    onError.accept("Historical price response could not be understood.");
                }
            }
        });
    }

    private static boolean isSupportedLookback(String lookback)
    {
        return "6h".equals(lookback) || "24h".equals(lookback)
            || "7d".equals(lookback) || "30d".equals(lookback)
            || "6m".equals(lookback) || "1y".equals(lookback);
    }

    private static java.math.BigDecimal readDecimal(JsonObject object, String key)
    {
        if (!object.has(key) || object.get(key).isJsonNull())
        {
            return null;
        }
        try
        {
            return object.get(key).getAsBigDecimal();
        }
        catch (RuntimeException exception)
        {
            return null;
        }
    }

    private static Long readLong(JsonObject object, String key)
    {
        if (!object.has(key) || object.get(key).isJsonNull())
        {
            return null;
        }

        try
        {
            return object.get(key).getAsBigDecimal().longValueExact();
        }
        catch (ArithmeticException | NumberFormatException exception)
        {
            return null;
        }
    }

    private static String safeMessage(Exception exception)
    {
        String message = exception.getMessage();
        return message == null || message.trim().isEmpty() ? "connection problem" : message;
    }
}
