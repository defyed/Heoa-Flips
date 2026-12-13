package com.heoa.flips;

import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class MarketActivityAnalyzerTest
{
    private MarketVolumeObservation bucket(long timestamp, long high, long low)
    {
        return new MarketVolumeObservation(4151, timestamp, BigDecimal.ONE, BigDecimal.ONE, high, low);
    }

    @Test
    public void waitsForSixPreviousBucketsBeforeCallingActivity()
    {
        MarketActivityAnalyzer analyzer = new MarketActivityAnalyzer();
        for (int i = 0; i < 6; i++)
        {
            analyzer.observe(bucket(100L + i, 10L, 10L));
        }
        MarketActivityAnalyzer.Signal signal = analyzer.observe(bucket(106L, 10L, 10L));
        assertEquals(MarketActivityAnalyzer.Level.NORMAL, signal.getLevel());
    }

    @Test
    public void flagsHighVolumeWithSellSideImbalance()
    {
        MarketActivityAnalyzer analyzer = new MarketActivityAnalyzer();
        for (int i = 0; i < 6; i++)
        {
            analyzer.observe(bucket(100L + i, 10L, 10L));
        }
        MarketActivityAnalyzer.Signal signal = analyzer.observe(bucket(106L, 10L, 100L));
        assertEquals(MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY, signal.getLevel());
    }

    @Test
    public void flagsHighVolumeWithBuySideImbalance()
    {
        MarketActivityAnalyzer analyzer = new MarketActivityAnalyzer();
        for (int i = 0; i < 6; i++)
        {
            analyzer.observe(bucket(100L + i, 100L, 10L));
        }
        MarketActivityAnalyzer.Signal signal = analyzer.observe(bucket(106L, 100L, 10L));
        assertEquals(MarketActivityAnalyzer.Level.HEAVY_BUY_ACTIVITY, signal.getLevel());
    }

    @Test
    public void duplicateOrOlderBucketDoesNotReplaceLatestSignal()
    {
        MarketActivityAnalyzer analyzer = new MarketActivityAnalyzer();
        for (int i = 0; i < 6; i++)
        {
            analyzer.observe(bucket(100L + i, 10L, 10L));
        }
        MarketActivityAnalyzer.Signal latest = analyzer.observe(bucket(106L, 10L, 100L));
        MarketActivityAnalyzer.Signal duplicate = analyzer.observe(bucket(106L, 100L, 100L));
        assertSame(latest, duplicate);
    }
}
