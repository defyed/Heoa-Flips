package com.heoa.flips;

import java.time.Instant;

/** A fill delta observed locally when RuneLite reports a GE offer update. */
public final class GeFillRecord
{
    private final int slot;
    private final int itemId;
    private final boolean buy;
    private final int quantity;
    private final long totalGp;
    private final long averagePrice;
    private final Instant observedAt;

    public GeFillRecord(int slot, int itemId, boolean buy, int quantity, long totalGp, Instant observedAt)
    {
        this.slot = slot;
        this.itemId = itemId;
        this.buy = buy;
        this.quantity = quantity;
        this.totalGp = totalGp;
        this.averagePrice = quantity > 0 ? totalGp / quantity : 0L;
        this.observedAt = observedAt;
    }

    public int getSlot() { return slot; }
    public int getItemId() { return itemId; }
    public boolean isBuy() { return buy; }
    public int getQuantity() { return quantity; }
    public long getTotalGp() { return totalGp; }
    public long getAveragePrice() { return averagePrice; }
    public Instant getObservedAt() { return observedAt; }
}
