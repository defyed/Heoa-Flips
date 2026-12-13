package com.heoa.flips;

public final class MarketObservation
{
    /** Public observations normally refresh about once per minute; allow a cautious 3-minute window. */
    public static final long FRESHNESS_LIMIT_SECONDS = 180L;

    private final int itemId;
    private final Long instantBuyPrice;
    private final Long instantBuyTime;
    private final Long instantSellPrice;
    private final Long instantSellTime;

    public MarketObservation(int itemId, Long instantBuyPrice, Long instantBuyTime,
                             Long instantSellPrice, Long instantSellTime)
    {
        this.itemId = itemId;
        this.instantBuyPrice = instantBuyPrice;
        this.instantBuyTime = instantBuyTime;
        this.instantSellPrice = instantSellPrice;
        this.instantSellTime = instantSellTime;
    }

    public int getItemId() { return itemId; }
    public Long getInstantBuyPrice() { return instantBuyPrice; }
    public Long getInstantBuyTime() { return instantBuyTime; }
    public Long getInstantSellPrice() { return instantSellPrice; }
    public Long getInstantSellTime() { return instantSellTime; }

    public long getBuyAgeSeconds(long nowEpochSeconds)
    {
        return ageSeconds(instantBuyTime, nowEpochSeconds);
    }

    public long getSellAgeSeconds(long nowEpochSeconds)
    {
        return ageSeconds(instantSellTime, nowEpochSeconds);
    }

    public boolean isBuyFresh(long nowEpochSeconds)
    {
        return instantBuyPrice != null && instantBuyPrice > 0L
            && getBuyAgeSeconds(nowEpochSeconds) <= FRESHNESS_LIMIT_SECONDS;
    }

    public boolean isSellFresh(long nowEpochSeconds)
    {
        return instantSellPrice != null && instantSellPrice > 0L
            && getSellAgeSeconds(nowEpochSeconds) <= FRESHNESS_LIMIT_SECONDS;
    }

    private static long ageSeconds(Long timestamp, long nowEpochSeconds)
    {
        if (timestamp == null || timestamp < 0L || timestamp > nowEpochSeconds)
        {
            return Long.MAX_VALUE;
        }
        return nowEpochSeconds - timestamp;
    }
}
