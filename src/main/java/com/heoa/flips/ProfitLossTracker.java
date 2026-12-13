package com.heoa.flips;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

/**
 * Session-local FIFO profit/loss ledger based only on fills observed by this client.
 * Holdings that existed before tracking began are intentionally not assigned a cost basis.
 */
public final class ProfitLossTracker
{
    private final Deque<Lot> openLots = new ArrayDeque<>();
    private long realizedNetGp;
    private long lastUpdatedAtMillis;

    public synchronized void record(GeFillTracker.FillDelta fill)
    {
        if (fill == null || fill.getQuantity() <= 0 || fill.getTotalGp() <= 0)
        {
            return;
        }
        lastUpdatedAtMillis = fill.getObservedAtEpochMillis();
        if (fill.getSide() == GeFillTracker.Side.BUY)
        {
            openLots.addLast(new Lot(fill.getItemId(), fill.getQuantity(),
                fill.getTotalGp(), fill.getObservedAtEpochMillis()));
            return;
        }

        int remaining = fill.getQuantity();
        long proceedsRemaining = fill.getTotalGp();
        Iterator<Lot> iterator = openLots.iterator();
        while (remaining > 0 && iterator.hasNext())
        {
            Lot lot = iterator.next();
            if (lot.itemId != fill.getItemId())
            {
                continue;
            }
            int matched = Math.min(remaining, lot.quantity);
            long cost = matched == lot.quantity ? lot.totalCostGp
                : (lot.totalCostGp / lot.quantity) * matched;
            long grossProceeds = matched == remaining ? proceedsRemaining
                : (proceedsRemaining / remaining) * matched;
            long averageSalePrice = grossProceeds / matched;
            long tax = safeMultiply(MarketMath.calculateTax(averageSalePrice), matched);
            long netProceeds = Math.max(0L, grossProceeds - tax);
            realizedNetGp = safeAdd(realizedNetGp, netProceeds - cost);
            lot.quantity -= matched;
            lot.totalCostGp -= cost;
            remaining -= matched;
            proceedsRemaining -= proceeds;
            if (lot.quantity == 0)
            {
                iterator.remove();
            }
        }
    }

    public synchronized Snapshot snapshot(long nowMillis, long timeframeMillis,
                                          int itemId, Long currentInstantSellPrice)
    {
        long cutoff = timeframeMillis <= 0 ? Long.MIN_VALUE : nowMillis - timeframeMillis;
        long unrealized = 0L;
        long trackedCost = 0L;
        long trackedQuantity = 0L;
        for (Lot lot : openLots)
        {
            if (lot.observedAtMillis < cutoff || (itemId > 0 && lot.itemId != itemId))
            {
                continue;
            }
            trackedCost = safeAdd(trackedCost, lot.totalCostGp);
            trackedQuantity = safeAdd(trackedQuantity, lot.quantity);
            if (currentInstantSellPrice != null && currentInstantSellPrice > 0)
            {
                long gross = safeMultiply(lot.quantity, currentInstantSellPrice);
                long net = Math.max(0L, gross - MarketMath.calculateTax(currentInstantSellPrice) * lot.quantity);
                unrealized = safeAdd(unrealized, net - lot.totalCostGp);
            }
        }
        return new Snapshot(realizedNetGp, unrealized, trackedCost, trackedQuantity,
            currentInstantSellPrice != null && currentInstantSellPrice > 0, lastUpdatedAtMillis);
    }

    public synchronized void clear()
    {
        openLots.clear();
        realizedNetGp = 0L;
        lastUpdatedAtMillis = 0L;
    }

    private static long safeAdd(long a, long b)
    {
        if (b > 0 && a > Long.MAX_VALUE - b) return Long.MAX_VALUE;
        if (b < 0 && a < Long.MIN_VALUE - b) return Long.MIN_VALUE;
        return a + b;
    }

    private static long safeMultiply(long a, long b)
    {
        if (a <= 0 || b <= 0) return 0L;
        return a > Long.MAX_VALUE / b ? Long.MAX_VALUE : a * b;
    }

    private static final class Lot
    {
        private final int itemId;
        private int quantity;
        private long totalCostGp;
        private final long observedAtMillis;
        private Lot(int itemId, int quantity, long totalCostGp, long observedAtMillis)
        {
            this.itemId = itemId;
            this.quantity = quantity;
            this.totalCostGp = totalCostGp;
            this.observedAtMillis = observedAtMillis;
        }
    }

    public static final class Snapshot
    {
        private final long realizedNetGp, unrealizedNetGp, trackedCostGp, trackedQuantity;
        private final boolean hasCurrentPrice;
        private final long lastUpdatedAtMillis;
        private Snapshot(long realizedNetGp, long unrealizedNetGp, long trackedCostGp,
                         long trackedQuantity, boolean hasCurrentPrice, long lastUpdatedAtMillis)
        {
            this.realizedNetGp = realizedNetGp;
            this.unrealizedNetGp = unrealizedNetGp;
            this.trackedCostGp = trackedCostGp;
            this.trackedQuantity = trackedQuantity;
            this.hasCurrentPrice = hasCurrentPrice;
            this.lastUpdatedAtMillis = lastUpdatedAtMillis;
        }
        public long getRealizedNetGp() { return realizedNetGp; }
        public long getUnrealizedNetGp() { return unrealizedNetGp; }
        public long getTrackedCostGp() { return trackedCostGp; }
        public long getTrackedQuantity() { return trackedQuantity; }
        public boolean hasCurrentPrice() { return hasCurrentPrice; }
        public long getLastUpdatedAtMillis() { return lastUpdatedAtMillis; }
    }
}
