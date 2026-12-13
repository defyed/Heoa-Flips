package com.heoa.flips;

/** Applies the selected trade horizon and risk tolerance to candidate ranking. */
public final class StrategyAdvisor
{
    private StrategyAdvisor() { }

    public static boolean isAllowed(long netPerItem, MarketActivityAnalyzer.Signal signal,
                                    String timeframe, String risk)
    {
        if (netPerItem <= 0L) return false;
        MarketActivityAnalyzer.Level level = signal == null
            ? MarketActivityAnalyzer.Level.INSUFFICIENT_DATA : signal.getLevel();

        if ("Low".equals(risk))
        {
            if (level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY
                || level == MarketActivityAnalyzer.Level.UNUSUAL_VOLUME) return false;
            if ("5m".equals(timeframe)
                && level != MarketActivityAnalyzer.Level.NORMAL
                && level != MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY) return false;
        }
        else if ("Medium".equals(risk))
        {
            if (level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY) return false;
            if ("5m".equals(timeframe) && level == MarketActivityAnalyzer.Level.INSUFFICIENT_DATA) return false;
        }
        return true;
    }

    public static double score(long netPerItem, MarketActivityAnalyzer.Signal signal,
                               String timeframe)
    {
        if (netPerItem <= 0L) return 0.0d;
        if (signal == null) return netPerItem * 0.45d;
        MarketActivityAnalyzer.Level level = signal.getLevel();
        double multiplier = 1.0d;
        if (level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY) multiplier = 0.35d;
        else if (level == MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY) multiplier = 1.35d;
        else if (level == MarketActivityAnalyzer.Level.UNUSUAL_VOLUME) multiplier = 0.8d;
        else if (level == MarketActivityAnalyzer.Level.INSUFFICIENT_DATA) multiplier = 0.45d;

        if ("5m".equals(timeframe) || "30m".equals(timeframe))
        {
            double volumeBoost = Math.min(0.5d, Math.max(0.0d, signal.getVolumeRatio() - 1.0d) * 0.1d);
            multiplier += volumeBoost;
        }
        else if ("24h".equals(timeframe) && level == MarketActivityAnalyzer.Level.NORMAL)
        {
            multiplier += 0.1d;
        }
        return netPerItem * multiplier;
    }
}
