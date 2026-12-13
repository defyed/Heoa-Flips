package com.heoa.flips;

import java.util.HashMap;
import java.util.Map;

/**
 * Converts RuneLite GE offer snapshots into incremental, locally observed fills.
 *
 * This class deliberately does not infer fills when an offer first appears or when
 * an offer is replaced. A matching prior snapshot is required before a delta is emitted.
 */
public final class GeFillTracker
{
    private final Map<Integer, OfferSnapshot> previousBySlot = new HashMap<>();

    /**
     * Establishes a baseline without reporting existing quantities as new fills.
     */
    public void seed(int slot, OfferSnapshot snapshot)
    {
        if (snapshot == null || !snapshot.isActive())
        {
            previousBySlot.remove(slot);
            return;
        }
        previousBySlot.put(slot, snapshot);
    }

    /**
     * Observes an updated offer. Returns a fill only when the same offer has a
     * positive increase in both filled quantity and cumulative GP.
     */
    public FillDelta observe(int slot, OfferSnapshot current, long observedAtEpochMillis)
    {
        if (current == null || !current.isActive())
        {
            previousBySlot.remove(slot);
            return null;
        }

        OfferSnapshot previous = previousBySlot.get(slot);
        previousBySlot.put(slot, current);

        if (previous == null || !previous.sameOffer(current))
        {
            return null;
        }

        int quantityDelta = current.getFilledQuantity() - previous.getFilledQuantity();
        long gpDelta = current.getCumulativeGp() - previous.getCumulativeGp();
        if (quantityDelta <= 0 || gpDelta <= 0)
        {
            return null;
        }

        return new FillDelta(
            slot,
            current.getItemId(),
            current.getSide(),
            quantityDelta,
            gpDelta,
            gpDelta / quantityDelta,
            observedAtEpochMillis
        );
    }

    public void clear()
    {
        previousBySlot.clear();
    }

    public enum Side
    {
        BUY,
        SELL
    }

    public static final class OfferSnapshot
    {
        private final int itemId;
        private final long offerPrice;
        private final int totalQuantity;
        private final int filledQuantity;
        private final long cumulativeGp;
        private final Side side;
        private final boolean active;

        public OfferSnapshot(int itemId, long offerPrice, int totalQuantity,
                             int filledQuantity, long cumulativeGp, Side side, boolean active)
        {
            this.itemId = itemId;
            this.offerPrice = offerPrice;
            this.totalQuantity = totalQuantity;
            this.filledQuantity = filledQuantity;
            this.cumulativeGp = cumulativeGp;
            this.side = side;
            this.active = active;
        }

        public int getItemId() { return itemId; }
        public long getOfferPrice() { return offerPrice; }
        public int getTotalQuantity() { return totalQuantity; }
        public int getFilledQuantity() { return filledQuantity; }
        public long getCumulativeGp() { return cumulativeGp; }
        public Side getSide() { return side; }
        public boolean isActive() { return active; }

        private boolean sameOffer(OfferSnapshot other)
        {
            return itemId == other.itemId
                && offerPrice == other.offerPrice
                && totalQuantity == other.totalQuantity
                && side == other.side;
        }
    }

    public static final class FillDelta
    {
        private final int slot;
        private final int itemId;
        private final Side side;
        private final int quantity;
        private final long totalGp;
        private final long averagePrice;
        private final long observedAtEpochMillis;

        private FillDelta(int slot, int itemId, Side side, int quantity,
                          long totalGp, long averagePrice, long observedAtEpochMillis)
        {
            this.slot = slot;
            this.itemId = itemId;
            this.side = side;
            this.quantity = quantity;
            this.totalGp = totalGp;
            this.averagePrice = averagePrice;
            this.observedAtEpochMillis = observedAtEpochMillis;
        }

        public int getSlot() { return slot; }
        public int getItemId() { return itemId; }
        public Side getSide() { return side; }
        public int getQuantity() { return quantity; }
        public long getTotalGp() { return totalGp; }
        public long getAveragePrice() { return averagePrice; }
        public long getObservedAtEpochMillis() { return observedAtEpochMillis; }
    }
}
