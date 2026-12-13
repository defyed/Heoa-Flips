package com.heoa.flips;

import org.junit.Test;
import static org.junit.Assert.*;

public class StrategyAdvisorTest
{
    private MarketActivityAnalyzer.Signal signal(MarketActivityAnalyzer.Level level)
    {
        try
        {
            java.lang.reflect.Constructor<MarketActivityAnalyzer.Signal> constructor =
                MarketActivityAnalyzer.Signal.class.getDeclaredConstructor(
                    MarketActivityAnalyzer.Level.class, double.class, long.class, long.class, long.class);
            constructor.setAccessible(true);
            return constructor.newInstance(level, 3.0d, 90L, 10L, 100L);
        }
        catch (Exception ex)
        {
            throw new AssertionError(ex);
        }
    }

    @Test
    public void lowRiskRejectsSellPressureAndUnusualVolume()
    {
        assertFalse(StrategyAdvisor.isAllowed(100L,
            signal(MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY), "2h", "Low"));
        assertFalse(StrategyAdvisor.isAllowed(100L,
            signal(MarketActivityAnalyzer.Level.UNUSUAL_VOLUME), "2h", "Low"));
        assertTrue(StrategyAdvisor.isAllowed(100L,
            signal(MarketActivityAnalyzer.Level.NORMAL), "2h", "Low"));
    }

    @Test
    public void shortLowRiskWindowRequiresActivityBaseline()
    {
        assertFalse(StrategyAdvisor.isAllowed(100L, null, "5m", "Low"));
        assertTrue(StrategyAdvisor.isAllowed(100L,
            signal(MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY), "5m", "Low"));
    }

    @Test
    public void riskAndTimeframeAffectCandidateRanking()
    {
        MarketActivityAnalyzer.Signal normal = signal(MarketActivityAnalyzer.Level.NORMAL);
        MarketActivityAnalyzer.Signal buyer = signal(MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY);
        assertTrue(StrategyAdvisor.score(1000L, buyer, "5m")
            > StrategyAdvisor.score(1000L, normal, "5m"));
        assertFalse(StrategyAdvisor.isAllowed(1000L,
            signal(MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY), "30m", "Medium"));
        assertTrue(StrategyAdvisor.isAllowed(1000L,
            signal(MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY), "30m", "High"));
    }

    @Test
    public void rejectsNonProfitableTradeEstimates()
    {
        assertFalse(StrategyAdvisor.isAllowed(0L, null, "8h", "High"));
        assertFalse(StrategyAdvisor.isAllowed(-1L, null, "24h", "High"));
    }

    private MarketTrendAnalyzer.Signal trend(MarketTrendAnalyzer.Level level)
    {
        try
        {
            java.lang.reflect.Constructor<MarketTrendAnalyzer.Signal> constructor =
                MarketTrendAnalyzer.Signal.class.getDeclaredConstructor(
                    MarketTrendAnalyzer.Level.class, double.class, double.class, long.class);
            constructor.setAccessible(true);
            return constructor.newInstance(level, 1.5d, 2.0d, 100L);
        }
        catch (Exception ex)
        {
            throw new AssertionError(ex);
        }
    }

    @Test
    public void horizonRiskFiltersAndRankingUseTheSelectedTrend()
    {
        MarketTrendAnalyzer.Signal rising = trend(MarketTrendAnalyzer.Level.RISING);
        MarketTrendAnalyzer.Signal falling = trend(MarketTrendAnalyzer.Level.FALLING);
        assertTrue(StrategyAdvisor.isAllowedTrend(1000L, rising, "8h", "Low"));
        assertFalse(StrategyAdvisor.isAllowedTrend(1000L, falling, "8h", "Low"));
        assertFalse(StrategyAdvisor.isAllowedTrend(1000L, falling, "24h", "Medium"));
        assertTrue(StrategyAdvisor.isAllowedTrend(1000L, falling, "24h", "High"));
        assertTrue(StrategyAdvisor.scoreTrend(1000L, rising, "8h")
            > StrategyAdvisor.scoreTrend(1000L, falling, "8h"));
    }

}
