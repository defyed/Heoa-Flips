package com.heoa.flips;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Conservative activity detector. It compares each new five-minute bucket
 * with the preceding buckets for the same item. It is a warning signal,
 * never a prediction that a price must rise or fall.
 */
public final class MarketActivityAnalyzer
{
    private static final int BASELINE_BUCKETS = 6;
    private static final int MAX_BUCKETS = 13;
    private static final double VOLUME_SPIKE_MULTIPLIER = 2.0;
    private static final double IMBALANCE_MULTIPLIER = 1.5;
    private static final long MINIMUM_SPIKE_VOLUME = 10L;

    private final Map<Integer, Deque<MarketVolumeObservation>> history = new HashMap<>();
    private final Map<Integer, Signal> latestSignals = new HashMap<>();

    public synchronized Signal observe(MarketVolumeObservation observation)
    {
        if (observation == null || observation.getTimestamp() == null
            || observation.getTimestamp() < 0L || !observation.hasVolumeData())
        {
            return Signal.insufficient();
        }

        Deque<MarketVolumeObservation> buckets =
            history.computeIfAbsent(observation.getItemId(), ignored -> new ArrayDeque<>());

        MarketVolumeObservation last = buckets.peekLast();
        if (last != null && observation.getTimestamp() <= last.getTimestamp())
        {
            return latestSignals.getOrDefault(observation.getItemId(), Signal.insufficient());
        }

        long baselineTotal = 0L;
        int baselineCount = 0;
        for (MarketVolumeObservation prior : buckets)
        {
            long volume = prior.getTotalObservedVolume();
            if (volume > 0L)
            {
                baselineTotal = saturatingAdd(baselineTotal, volume);
                baselineCount++;
            }
        }

        Signal signal = Signal.insufficient();
        if (baselineCount >= BASELINE_BUCKETS)
        {
            double baselineAverage = (double) baselineTotal / baselineCount;
            long currentVolume = observation.getTotalObservedVolume();
            double volumeRatio = baselineAverage <= 0.0 ? 0.0 : currentVolume / baselineAverage;
            long highVolume = nonNegative(observation.getHighPriceVolume());
            long lowVolume = nonNegative(observation.getLowPriceVolume());

            if (currentVolume >= MINIMUM_SPIKE_VOLUME
                && volumeRatio >= VOLUME_SPIKE_MULTIPLIER)
            {
                if (lowVolume > highVolume * IMBALANCE_MULTIPLIER)
                {
                    signal = new Signal(Level.HEAVY_SELL_ACTIVITY, volumeRatio,
                        highVolume, lowVolume, observation.getTimestamp());
                }
                else if (highVolume > lowVolume * IMBALANCE_MULTIPLIER)
                {
                    signal = new Signal(Level.HEAVY_BUY_ACTIVITY, volumeRatio,
                        highVolume, lowVolume, observation.getTimestamp());
                }
                else
                {
                    signal = new Signal(Level.UNUSUAL_VOLUME, volumeRatio,
                        highVolume, lowVolume, observation.getTimestamp());
                }
            }
            else
            {
                signal = new Signal(Level.NORMAL, volumeRatio,
                    highVolume, lowVolume, observation.getTimestamp());
            }
        }

        buckets.addLast(observation);
        while (buckets.size() > MAX_BUCKETS)
        {
            buckets.removeFirst();
        }
        latestSignals.put(observation.getItemId(), signal);
        return signal;
    }

    public synchronized Signal getLatestSignal(int itemId)
    {
        return latestSignals.getOrDefault(itemId, Signal.insufficient());
    }

    public synchronized void clear()
    {
        history.clear();
        latestSignals.clear();
    }

    private static long nonNegative(Long value)
    {
        return value == null ? 0L : Math.max(0L, value);
    }

    private static long saturatingAdd(long left, long right)
    {
        return Long.MAX_VALUE - left < right ? Long.MAX_VALUE : left + right;
    }

    public enum Level
    {
        INSUFFICIENT_DATA,
        NORMAL,
        HEAVY_SELL_ACTIVITY,
        HEAVY_BUY_ACTIVITY,
        UNUSUAL_VOLUME
    }

    public static final class Signal
    {
        private final Level level;
        private final double volumeRatio;
        private final long highPriceVolume;
        private final long lowPriceVolume;
        private final long timestamp;

        private Signal(Level level, double volumeRatio, long highPriceVolume,
                       long lowPriceVolume, long timestamp)
        {
            this.level = level;
            this.volumeRatio = volumeRatio;
            this.highPriceVolume = highPriceVolume;
            this.lowPriceVolume = lowPriceVolume;
            this.timestamp = timestamp;
        }

        private static Signal insufficient()
        {
            return new Signal(Level.INSUFFICIENT_DATA, 0.0, 0L, 0L, -1L);
        }

        public Level getLevel() { return level; }
        public double getVolumeRatio() { return volumeRatio; }
        public long getHighPriceVolume() { return highPriceVolume; }
        public long getLowPriceVolume() { return lowPriceVolume; }
        public long getTimestamp() { return timestamp; }

        public String getDisplayLabel()
        {
            switch (level)
            {
                case NORMAL: return "Normal volume";
                case HEAVY_SELL_ACTIVITY: return "Heavy sell activity";
                case HEAVY_BUY_ACTIVITY: return "Heavy buy activity";
                case UNUSUAL_VOLUME: return "Unusual volume";
                default: return "Building baseline";
            }
        }
    }
}
