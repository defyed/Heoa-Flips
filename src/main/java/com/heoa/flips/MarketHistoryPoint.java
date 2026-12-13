package com.heoa.flips;

import java.math.BigDecimal;

/** One historical aggregate returned by the OSRS Wiki v2 time-series endpoint. */
public final class MarketHistoryPoint
{
    private final long timestamp;
    private final BigDecimal averageHighPrice;
    private final BigDecimal averageLowPrice;
    private final Long highPriceVolume;
    private final Long lowPriceVolume;

    public MarketHistoryPoint(long timestamp, BigDecimal averageHighPrice,
                              BigDecimal averageLowPrice, Long highPriceVolume,
                              Long lowPriceVolume)
    {
        this.timestamp = timestamp;
        this.averageHighPrice = averageHighPrice;
        this.averageLowPrice = averageLowPrice;
        this.highPriceVolume = highPriceVolume;
        this.lowPriceVolume = lowPriceVolume;
    }

    public long getTimestamp() { return timestamp; }
    public BigDecimal getAverageHighPrice() { return averageHighPrice; }
    public BigDecimal getAverageLowPrice() { return averageLowPrice; }
    public Long getHighPriceVolume() { return highPriceVolume; }
    public Long getLowPriceVolume() { return lowPriceVolume; }
}
