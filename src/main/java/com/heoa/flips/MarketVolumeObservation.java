package com.heoa.flips;

import java.math.BigDecimal;

/**
 * One five-minute aggregate from the public OSRS price feed.
 * Volumes count observed completed trades, not outstanding GE offers.
 */
public final class MarketVolumeObservation
{
    private final int itemId;
    private final Long timestamp;
    private final BigDecimal averageHighPrice;
    private final BigDecimal averageLowPrice;
    private final Long highPriceVolume;
    private final Long lowPriceVolume;

    public MarketVolumeObservation(int itemId, Long timestamp,
                                    BigDecimal averageHighPrice, BigDecimal averageLowPrice,
                                    Long highPriceVolume, Long lowPriceVolume)
    {
        this.itemId = itemId;
        this.timestamp = timestamp;
        this.averageHighPrice = averageHighPrice;
        this.averageLowPrice = averageLowPrice;
        this.highPriceVolume = highPriceVolume;
        this.lowPriceVolume = lowPriceVolume;
    }

    public int getItemId() { return itemId; }
    public Long getTimestamp() { return timestamp; }
    public BigDecimal getAverageHighPrice() { return averageHighPrice; }
    public BigDecimal getAverageLowPrice() { return averageLowPrice; }
    public Long getHighPriceVolume() { return highPriceVolume; }
    public Long getLowPriceVolume() { return lowPriceVolume; }

    public long getTotalObservedVolume()
    {
        long high = highPriceVolume == null ? 0L : Math.max(0L, highPriceVolume);
        long low = lowPriceVolume == null ? 0L : Math.max(0L, lowPriceVolume);
        if (Long.MAX_VALUE - high < low)
        {
            return Long.MAX_VALUE;
        }
        return high + low;
    }

    public boolean hasVolumeData()
    {
        return (highPriceVolume != null && highPriceVolume >= 0L)
            || (lowPriceVolume != null && lowPriceVolume >= 0L);
    }
}
