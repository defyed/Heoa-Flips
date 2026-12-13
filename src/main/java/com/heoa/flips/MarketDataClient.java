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
    private static final String USER_AGENT = "Heoa-Flips/0.1.0 (RuneLite market research companion)";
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

                    JsonObject root = JsonParser.parseString(closeable.body().string()).getAsJsonObject();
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

                    JsonElement root = JsonParser.parseString(closeable.body().string());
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
