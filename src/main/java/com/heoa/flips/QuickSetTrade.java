package com.heoa.flips;

/** Immutable market recommendation selected for the optional GE quick-entry keybind. */
public final class QuickSetTrade
{
    private final int itemId;
    private final String itemName;
    private final long buyPrice;
    private final long sellPrice;
    private final long buyQuantity;
    private final long observedAtEpochSeconds;

    public QuickSetTrade(int itemId, String itemName, long buyPrice, long sellPrice,
                         long buyQuantity, long observedAtEpochSeconds)
    {
        if (itemId <= 0 || buyPrice <= 0L || sellPrice <= 0L || buyQuantity < 0L)
        {
            throw new IllegalArgumentException("Quick-entry recommendation values must be positive and valid.");
        }
        this.itemId = itemId;
        this.itemName = itemName == null ? "Unknown item" : itemName;
        this.buyPrice = buyPrice;
        this.sellPrice = sellPrice;
        this.buyQuantity = buyQuantity;
        this.observedAtEpochSeconds = Math.max(0L, observedAtEpochSeconds);
    }

    public int getItemId() { return itemId; }
    public String getItemName() { return itemName; }
    public long getBuyPrice() { return buyPrice; }
    public long getSellPrice() { return sellPrice; }
    public long getBuyQuantity() { return buyQuantity; }
    public long getObservedAtEpochSeconds() { return observedAtEpochSeconds; }
}
