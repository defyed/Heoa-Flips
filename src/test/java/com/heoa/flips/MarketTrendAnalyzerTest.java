package com.heoa.flips;

import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarketTrendAnalyzerTest
{
    private MarketVolumeObservation sample(int id, long timestamp, String price,
                                             long buyVolume, long sellVolume)
    {
        BigDecimal p = new BigDecimal(price);
        return new MarketVolumeObservation(id, timestamp, p, p, buyVolume, sellVolume);
    }

    @Test
    public void thirtyMinuteSignalUsesSixRecentFiveMinuteBucketsAgainstPriorSix()
    {
        MarketTrendAnalyzer analyzer = new MarketTrendAnalyzer();
        for (int i = 0; i < 6; i++)
        {
            analyzer.observeFiveMinute(sample(4151, i * 300L, "100", 20, 20));
        }
        for (int i = 6; i < 12; i++)
        {
            analyzer.observeFiveMinute(sample(4151, i * 300L, "103", 60, 10));
        }

        MarketTrendAnalyzer.Signal signal = analyzer.getSignal(4151, "30m");
        assertTrue(signal.hasData());
        assertEquals(MarketTrendAnalyzer.Level.HEAVY_BUY_ACTIVITY, signal.getLevel());
        assertTrue(signal.getPriceChangePercent() > 2.0d);
    }

    @Test
    public void twentyFourHourSignalRequiresFortyEightHourlyBuckets()
    {
        MarketTrendAnalyzer analyzer = new MarketTrendAnalyzer();
        for (int i = 0; i < 24; i++)
        {
            analyzer.observeHourly(sample(4151, i * 3600L, "100", 10, 10));
        }
        for (int i = 24; i < 47; i++)
        {
            analyzer.observeHourly(sample(4151, i * 3600L, "102", 30, 10));
        }
        assertFalse(analyzer.getSignal(4151, "24h").hasData());

        analyzer.observeHourly(sample(4151, 47 * 3600L, "102", 30, 10));
        assertTrue(analyzer.getSignal(4151, "24h").hasData());
        assertEquals(MarketTrendAnalyzer.Level.HEAVY_BUY_ACTIVITY,
            analyzer.getSignal(4151, "24h").getLevel());
    }

    @Test
    public void duplicateOrOlderBucketsDoNotReplaceHistory()
    {
        MarketTrendAnalyzer analyzer = new MarketTrendAnalyzer();
        analyzer.observeHourly(sample(4151, 100L, "100", 10, 10));
        analyzer.observeHourly(sample(4151, 100L, "200", 10, 10));
        analyzer.observeHourly(sample(4151, 99L, "300", 10, 10));
        assertFalse(analyzer.getSignal(4151, "2h").hasData());
    }

    @Test
    public void clearingRemovesWarmupHistory()
    {
        MarketTrendAnalyzer analyzer = new MarketTrendAnalyzer();
        for (int i = 0; i < 4; i++)
        {
            analyzer.observeHourly(sample(4151, i * 3600L, "100", 10, 10));
        }
        assertTrue(analyzer.getSignal(4151, "2h").hasData());
        analyzer.clear();
        assertFalse(analyzer.getSignal(4151, "2h").hasData());
    }

    @Test
    public void historicalSeriesSeedsHourlyAndFiveMinuteWindows()
    {
        MarketTrendAnalyzer analyzer = new MarketTrendAnalyzer();
        java.util.List<MarketHistoryPoint> hourly = new java.util.ArrayList<>();
        for (int i = 0; i < 48; i++)
        {
            String price = i < 24 ? "100" : "103";
            hourly.add(new MarketHistoryPoint((i + 1L) * 3600L,
                new BigDecimal(price), new BigDecimal(price), 30L, 10L));
        }
        analyzer.seedHourlyHistory(4151, hourly);
        assertEquals(MarketTrendAnalyzer.Level.HEAVY_BUY_ACTIVITY,
            analyzer.getSignal(4151, "24h").getLevel());

        java.util.List<MarketHistoryPoint> fiveMinute = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++)
        {
            String price = i < 6 ? "100" : "103";
            fiveMinute.add(new MarketHistoryPoint((i + 1L) * 300L,
                new BigDecimal(price), new BigDecimal(price), 30L, 10L));
        }
        analyzer.seedFiveMinuteHistory(4151, fiveMinute);
        assertEquals(MarketTrendAnalyzer.Level.HEAVY_BUY_ACTIVITY,
            analyzer.getSignal(4151, "30m").getLevel());
    }

}
