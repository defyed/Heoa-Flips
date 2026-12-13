package com.heoa.flips;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Builds independent horizon signals from the public five-minute and hourly
 * aggregate feeds. Signals are unavailable until enough distinct buckets exist.
 */
public final class MarketTrendAnalyzer
{
    private static final int FIVE_MINUTE_HISTORY = 12;
    private static final int HOURLY_HISTORY = 48;
    private final Map<Integer, Deque<MarketVolumeObservation>> fiveMinute = new HashMap<>();
    private final Map<Integer, Deque<MarketVolumeObservation>> hourly = new HashMap<>();

    public synchronized void observeFiveMinute(MarketVolumeObservation observation)
    {
        append(fiveMinute, observation, FIVE_MINUTE_HISTORY);
    }

    public synchronized void observeHourly(MarketVolumeObservation observation)
    {
        append(hourly, observation, HOURLY_HISTORY);
    }

    public synchronized Signal getSignal(int itemId, String timeframe)
    {
        if ("5m".equals(timeframe))
        {
            return compare(fiveMinute.get(itemId), 1);
        }
        if ("30m".equals(timeframe))
        {
            return compare(fiveMinute.get(itemId), 6);
        }
        if ("2h".equals(timeframe))
        {
            return compare(hourly.get(itemId), 2);
        }
        if ("8h".equals(timeframe))
        {
            return compare(hourly.get(itemId), 8);
        }
        if ("24h".equals(timeframe))
        {
            return compare(hourly.get(itemId), 24);
        }
        return Signal.insufficient();
    }

    public synchronized Map<String, Signal> getSignals(int itemId)
    {
        Map<String, Signal> signals = new HashMap<>();
        for (String timeframe : new String[]{"5m", "30m", "2h", "8h", "24h"})
        {
            signals.put(timeframe, getSignal(itemId, timeframe));
        }
        return Collections.unmodifiableMap(signals);
    }


    public synchronized void seedFiveMinuteHistory(int itemId, java.util.List<MarketHistoryPoint> points)
    {
        seedHistory(fiveMinute, itemId, points, 300L, 600L, FIVE_MINUTE_HISTORY);
    }

    public synchronized void seedHourlyHistory(int itemId, java.util.List<MarketHistoryPoint> points)
    {
        seedHistory(hourly, itemId, points, 3600L, 7200L, HOURLY_HISTORY);
    }

    private static void seedHistory(Map<Integer, Deque<MarketVolumeObservation>> history,
                                    int itemId, java.util.List<MarketHistoryPoint> points,
                                    long bucketSeconds, long maximumGapSeconds, int maximumSamples)
    {
        if (itemId <= 0 || points == null || points.size() < 2)
        {
            return;
        }
        java.util.List<MarketHistoryPoint> sorted = new java.util.ArrayList<>(points);
        sorted.sort(java.util.Comparator.comparingLong(MarketHistoryPoint::getTimestamp));
        long priorTimestamp = -1L;
        long largestGap = 0L;
        for (MarketHistoryPoint point : sorted)
        {
            if (priorTimestamp >= 0L && point.getTimestamp() > priorTimestamp)
            {
                largestGap = Math.max(largestGap, point.getTimestamp() - priorTimestamp);
            }
            priorTimestamp = point.getTimestamp();
        }
        if (largestGap > maximumGapSeconds)
        {
            return;
        }

        java.util.Map<Long, HistoryAggregate> grouped = new java.util.TreeMap<>();
        for (MarketHistoryPoint point : sorted)
        {
            if (point.getTimestamp() <= 0L)
            {
                continue;
            }
            long bucket = (point.getTimestamp() / bucketSeconds) * bucketSeconds;
            HistoryAggregate aggregate = grouped.computeIfAbsent(bucket, ignored -> new HistoryAggregate());
            aggregate.add(point);
        }

        java.util.Map<Long, MarketVolumeObservation> merged = new java.util.TreeMap<>();
        for (Map.Entry<Long, HistoryAggregate> entry : grouped.entrySet())
        {
            merged.put(entry.getKey(), entry.getValue().toObservation(itemId, entry.getKey()));
        }
        Deque<MarketVolumeObservation> existing = history.get(itemId);
        if (existing != null)
        {
            for (MarketVolumeObservation observation : existing)
            {
                merged.put(observation.getTimestamp(), observation);
            }
        }
        Deque<MarketVolumeObservation> replacement = new ArrayDeque<>();
        int skip = Math.max(0, merged.size() - maximumSamples);
        int index = 0;
        for (MarketVolumeObservation observation : merged.values())
        {
            if (index++ >= skip)
            {
                replacement.addLast(observation);
            }
        }
        history.put(itemId, replacement);
    }

    private static final class HistoryAggregate
    {
        private java.math.BigDecimal highTotal = java.math.BigDecimal.ZERO;
        private java.math.BigDecimal lowTotal = java.math.BigDecimal.ZERO;
        private int highCount;
        private int lowCount;
        private long highVolume;
        private long lowVolume;

        private void add(MarketHistoryPoint point)
        {
            if (point.getAverageHighPrice() != null)
            {
                highTotal = highTotal.add(point.getAverageHighPrice());
                highCount++;
            }
            if (point.getAverageLowPrice() != null)
            {
                lowTotal = lowTotal.add(point.getAverageLowPrice());
                lowCount++;
            }
            long high = point.getHighPriceVolume() == null ? 0L : Math.max(0L, point.getHighPriceVolume());
            long low = point.getLowPriceVolume() == null ? 0L : Math.max(0L, point.getLowPriceVolume());
            highVolume = safeAdd(highVolume, high);
            lowVolume = safeAdd(lowVolume, low);
        }

        private MarketVolumeObservation toObservation(int itemId, long timestamp)
        {
            java.math.BigDecimal high = highCount == 0 ? null
                : highTotal.divide(java.math.BigDecimal.valueOf(highCount), java.math.MathContext.DECIMAL64);
            java.math.BigDecimal low = lowCount == 0 ? null
                : lowTotal.divide(java.math.BigDecimal.valueOf(lowCount), java.math.MathContext.DECIMAL64);
            return new MarketVolumeObservation(itemId, timestamp, high, low, highVolume, lowVolume);
        }
    }

    public synchronized void clear()
    {
        fiveMinute.clear();
        hourly.clear();
    }

    private static void append(Map<Integer, Deque<MarketVolumeObservation>> history,
                               MarketVolumeObservation observation, int maximum)
    {
        if (observation == null || observation.getTimestamp() == null
            || observation.getTimestamp() < 0L || !observation.hasVolumeData())
        {
            return;
        }
        Deque<MarketVolumeObservation> samples =
            history.computeIfAbsent(observation.getItemId(), ignored -> new ArrayDeque<>());
        MarketVolumeObservation last = samples.peekLast();
        if (last != null && observation.getTimestamp() <= last.getTimestamp())
        {
            return;
        }
        samples.addLast(observation);
        while (samples.size() > maximum)
        {
            samples.removeFirst();
        }
    }

    private static Signal compare(Deque<MarketVolumeObservation> samples, int window)
    {
        if (samples == null || samples.size() < window * 2)
        {
            return Signal.insufficient();
        }
        MarketVolumeObservation[] values = samples.toArray(new MarketVolumeObservation[0]);
        int split = values.length - window * 2;
        int previousStart = split;
        int currentStart = split + window;
        Stats previous = aggregate(values, previousStart, currentStart);
        Stats current = aggregate(values, currentStart, values.length);
        if (previous.priceCount == 0 || current.priceCount == 0 || previous.volume <= 0L)
        {
            return Signal.insufficient();
        }
        double previousPrice = previous.priceTotal / previous.priceCount;
        double currentPrice = current.priceTotal / current.priceCount;
        if (previousPrice <= 0.0d || current.volume <= 0L)
        {
            return Signal.insufficient();
        }
        double change = (currentPrice - previousPrice) / previousPrice;
        double volumeRatio = (double) current.volume / previous.volume;
        Level level;
        if (current.sellVolume > current.buyVolume * 1.3d && change < -0.002d)
        {
            level = Level.HEAVY_SELL_ACTIVITY;
        }
        else if (current.buyVolume > current.sellVolume * 1.3d && change > 0.002d)
        {
            level = Level.HEAVY_BUY_ACTIVITY;
        }
        else if (change > 0.002d)
        {
            level = Level.RISING;
        }
        else if (change < -0.002d)
        {
            level = Level.FALLING;
        }
        else
        {
            level = Level.FLAT;
        }
        return new Signal(level, change * 100.0d, volumeRatio,
            values[values.length - 1].getTimestamp());
    }

    private static Stats aggregate(MarketVolumeObservation[] values, int start, int end)
    {
        Stats stats = new Stats();
        for (int i = start; i < end; i++)
        {
            MarketVolumeObservation value = values[i];
            if (value.getAverageHighPrice() != null && value.getAverageLowPrice() != null)
            {
                stats.priceTotal += value.getAverageHighPrice().add(value.getAverageLowPrice())
                    .doubleValue() / 2.0d;
                stats.priceCount++;
            }
            long buy = value.getHighPriceVolume() == null ? 0L : Math.max(0L, value.getHighPriceVolume());
            long sell = value.getLowPriceVolume() == null ? 0L : Math.max(0L, value.getLowPriceVolume());
            stats.buyVolume = safeAdd(stats.buyVolume, buy);
            stats.sellVolume = safeAdd(stats.sellVolume, sell);
            stats.volume = safeAdd(stats.volume, safeAdd(buy, sell));
        }
        return stats;
    }

    private static long safeAdd(long a, long b)
    {
        return Long.MAX_VALUE - a < b ? Long.MAX_VALUE : a + b;
    }

    private static final class Stats
    {
        private double priceTotal;
        private int priceCount;
        private long buyVolume;
        private long sellVolume;
        private long volume;
    }

    public enum Level
    {
        INSUFFICIENT_DATA, FLAT, RISING, FALLING, HEAVY_BUY_ACTIVITY, HEAVY_SELL_ACTIVITY
    }

    public static final class Signal
    {
        private final Level level;
        private final double priceChangePercent;
        private final double volumeRatio;
        private final long timestamp;

        private Signal(Level level, double priceChangePercent, double volumeRatio, long timestamp)
        {
            this.level = level;
            this.priceChangePercent = priceChangePercent;
            this.volumeRatio = volumeRatio;
            this.timestamp = timestamp;
        }

        private static Signal insufficient()
        {
            return new Signal(Level.INSUFFICIENT_DATA, 0.0d, 0.0d, -1L);
        }

        public Level getLevel() { return level; }
        public double getPriceChangePercent() { return priceChangePercent; }
        public double getVolumeRatio() { return volumeRatio; }
        public long getTimestamp() { return timestamp; }
        public boolean hasData() { return level != Level.INSUFFICIENT_DATA; }
    }
}
