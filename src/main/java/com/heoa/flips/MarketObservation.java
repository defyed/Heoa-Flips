package com.heoa.flips;

public final class MarketObservation
{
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
        return instantBuyTime == null ? Long.MAX_VALUE : Math.max(0L, nowEpochSeconds - instantBuyTime);
    }

    public long getSellAgeSeconds(long nowEpochSeconds)
    {
        return instantSellTime == null ? Long.MAX_VALUE : Math.max(0L, nowEpochSeconds - instantSellTime);
    }
}
