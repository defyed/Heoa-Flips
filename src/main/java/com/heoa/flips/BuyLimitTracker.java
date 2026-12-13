package com.heoa.flips;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Tracks observed completed GE purchases using OSRS's four-hour window anchored
 * to the first completed purchase. Unknown pre-tracking history is blocked for
 * four hours rather than guessed.
 */
public final class BuyLimitTracker
{
    private static final long WINDOW_MILLIS = 4L * 60L * 60L * 1000L;
    private long trackingStartedAtMillis;
    private final Map<Integer, Window> windows = new HashMap<>();

    public synchronized void startTracking(long nowMillis)
    {
        if (trackingStartedAtMillis <= 0L)
        {
            trackingStartedAtMillis = Math.max(1L, nowMillis);
        }
    }

    public synchronized boolean isHistoryReady(long nowMillis)
    {
        return trackingStartedAtMillis > 0L
            && nowMillis >= trackingStartedAtMillis
            && nowMillis - trackingStartedAtMillis >= WINDOW_MILLIS;
    }

    public synchronized void record(int itemId, long quantity, long timestampMillis)
    {
        if (itemId <= 0 || quantity <= 0L || timestampMillis <= 0L)
        {
            return;
        }
        startTracking(timestampMillis);
        Window window = windows.get(itemId);
        if (window == null || timestampMillis >= safeAdd(window.startedAtMillis, WINDOW_MILLIS))
        {
            windows.put(itemId, new Window(timestampMillis, quantity));
        }
        else if (timestampMillis >= window.startedAtMillis)
        {
            window.quantity = safeAdd(window.quantity, quantity);
        }
    }

    public synchronized long getRemainingAllowance(Integer publishedLimit, int itemId,
                                                    long pendingBuyQuantity, long nowMillis)
    {
        if (publishedLimit == null || publishedLimit <= 0 || itemId <= 0 || pendingBuyQuantity < 0L
            || !isHistoryReady(nowMillis))
        {
            return 0L;
        }
        Window window = windows.get(itemId);
        long purchased = window != null
            && nowMillis >= window.startedAtMillis
            && nowMillis < safeAdd(window.startedAtMillis, WINDOW_MILLIS)
                ? window.quantity : 0L;
        long used = safeAdd(purchased, pendingBuyQuantity);
        return Math.max(0L, publishedLimit.longValue() - Math.min(publishedLimit.longValue(), used));
    }

    public synchronized void loadFrom(File file, long nowMillis) throws IOException
    {
        windows.clear();
        trackingStartedAtMillis = 0L;
        if (file == null || !file.isFile())
        {
            startTracking(nowMillis);
            return;
        }
        Properties properties = new Properties();
        try (FileInputStream input = new FileInputStream(file))
        {
            properties.load(input);
        }
        try
        {
            trackingStartedAtMillis = Long.parseLong(properties.getProperty("trackingStartedAt", "0"));
            if (trackingStartedAtMillis <= 0L || trackingStartedAtMillis > nowMillis)
            {
                throw new IllegalArgumentException("Invalid tracking start time");
            }
            for (String key : properties.stringPropertyNames())
            {
                if (!key.startsWith("item.") || !key.endsWith(".start"))
                {
                    continue;
                }
                String idText = key.substring(5, key.length() - 6);
                int itemId = Integer.parseInt(idText);
                long startedAt = Long.parseLong(properties.getProperty(key));
                long quantity = Long.parseLong(properties.getProperty("item." + itemId + ".quantity", "0"));
                if (itemId > 0 && startedAt > 0L && startedAt <= nowMillis && quantity > 0L)
                {
                    windows.put(itemId, new Window(startedAt, quantity));
                }
            }
        }
        catch (RuntimeException invalid)
        {
            windows.clear();
            trackingStartedAtMillis = Math.max(1L, nowMillis);
        }
    }

    public synchronized void saveTo(File file) throws IOException
    {
        if (file == null)
        {
            throw new IOException("Missing buy-limit ledger path");
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory())
        {
            throw new IOException("Could not create buy-limit ledger directory");
        }
        Properties properties = new Properties();
        properties.setProperty("version", "1");
        properties.setProperty("trackingStartedAt", Long.toString(trackingStartedAtMillis));
        for (Map.Entry<Integer, Window> entry : windows.entrySet())
        {
            properties.setProperty("item." + entry.getKey() + ".start",
                Long.toString(entry.getValue().startedAtMillis));
            properties.setProperty("item." + entry.getKey() + ".quantity",
                Long.toString(entry.getValue().quantity));
        }
        File temporary = new File(parent, file.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary))
        {
            properties.store(output, "Steezy Flips local buy-limit history");
            output.getFD().sync();
        }
        try
        {
            Files.move(temporary.toPath(), file.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException atomicMoveUnavailable)
        {
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public synchronized void clear()
    {
        trackingStartedAtMillis = 0L;
        windows.clear();
    }

    private static long safeAdd(long left, long right)
    {
        return Long.MAX_VALUE - left < right ? Long.MAX_VALUE : left + right;
    }

    private static final class Window
    {
        private final long startedAtMillis;
        private long quantity;

        private Window(long startedAtMillis, long quantity)
        {
            this.startedAtMillis = startedAtMillis;
            this.quantity = quantity;
        }
    }
}
