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
        MarketActivityAnalyzer.Level level = signal == null
            ? MarketActivityAnalyzer.Level.INSUFFICIENT_DATA : signal.getLevel();
        double multiplier;
        if ("5m".equals(timeframe))
        {
            multiplier = level == MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY ? 1.65d
                : level == MarketActivityAnalyzer.Level.NORMAL ? 1.0d
                : level == MarketActivityAnalyzer.Level.UNUSUAL_VOLUME ? 0.65d
                : level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY ? 0.20d : 0.10d;
        }
        else if ("30m".equals(timeframe))
        {
            multiplier = level == MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY ? 1.40d
                : level == MarketActivityAnalyzer.Level.NORMAL ? 1.10d
                : level == MarketActivityAnalyzer.Level.UNUSUAL_VOLUME ? 0.75d
                : level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY ? 0.35d : 0.40d;
        }
        else if ("2h".equals(timeframe))
        {
            multiplier = level == MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY ? 1.20d
                : level == MarketActivityAnalyzer.Level.NORMAL ? 1.10d
                : level == MarketActivityAnalyzer.Level.UNUSUAL_VOLUME ? 0.85d
                : level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY ? 0.55d : 0.75d;
        }
        else if ("8h".equals(timeframe))
        {
            multiplier = level == MarketActivityAnalyzer.Level.NORMAL ? 1.20d
                : level == MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY ? 1.05d
                : level == MarketActivityAnalyzer.Level.UNUSUAL_VOLUME ? 0.90d
                : level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY ? 0.65d : 0.85d;
        }
        else
        {
            multiplier = level == MarketActivityAnalyzer.Level.NORMAL ? 1.25d
                : level == MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY ? 0.95d
                : level == MarketActivityAnalyzer.Level.UNUSUAL_VOLUME ? 0.85d
                : level == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY ? 0.70d : 0.85d;
        }
        if (signal != null && ("5m".equals(timeframe) || "30m".equals(timeframe)))
        {
            multiplier += Math.min(0.25d, Math.max(0.0d, signal.getVolumeRatio() - 1.0d) * 0.05d);
        }
        return netPerItem * multiplier;
    }

    /** Uses an independently accumulated data window for the selected horizon. */
    public static boolean isAllowedTrend(long netPerItem, MarketTrendAnalyzer.Signal signal,
                                    String timeframe, String risk)
    {
        if (netPerItem <= 0L) return false;
        MarketTrendAnalyzer.Level level = signal == null
            ? MarketTrendAnalyzer.Level.INSUFFICIENT_DATA : signal.getLevel();
        if ("Low".equals(risk))
        {
            return level == MarketTrendAnalyzer.Level.FLAT
                || level == MarketTrendAnalyzer.Level.RISING
                || level == MarketTrendAnalyzer.Level.HEAVY_BUY_ACTIVITY;
        }
        if ("Medium".equals(risk))
        {
            return level != MarketTrendAnalyzer.Level.INSUFFICIENT_DATA
                && level != MarketTrendAnalyzer.Level.FALLING
                && level != MarketTrendAnalyzer.Level.HEAVY_SELL_ACTIVITY;
        }
        // High risk may consider a trade without a complete history window, but
        // the ranking still penalizes missing or deteriorating evidence.
        return true;
    }

    public static double scoreTrend(long netPerItem, MarketTrendAnalyzer.Signal signal,
                               String timeframe)
    {
        if (netPerItem <= 0L) return 0.0d;
        MarketTrendAnalyzer.Level level = signal == null
            ? MarketTrendAnalyzer.Level.INSUFFICIENT_DATA : signal.getLevel();
        double multiplier;
        switch (level)
        {
            case HEAVY_BUY_ACTIVITY: multiplier = 1.45d; break;
            case RISING: multiplier = 1.30d; break;
            case FLAT: multiplier = 1.00d; break;
            case FALLING: multiplier = 0.55d; break;
            case HEAVY_SELL_ACTIVITY: multiplier = 0.25d; break;
            default: multiplier = 0.10d; break;
        }
        if (signal != null && signal.hasData())
        {
            multiplier += Math.min(0.20d, Math.max(0.0d, signal.getVolumeRatio() - 1.0d) * 0.04d);
            // A rising market can improve a prospective exit reference, but
            // very large moves are capped so a spike cannot dominate ranking.
            multiplier += Math.max(-0.15d, Math.min(0.15d, signal.getPriceChangePercent() * 0.02d));
        }
        return netPerItem * multiplier;
    }
}
