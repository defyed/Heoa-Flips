package com.heoa.flips;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;

/**
 * FIFO profit/loss ledger based only on fills observed by this client.
 * Unsold lots remain open regardless of age; realized results are filtered by
 * the reporting timeframe when a snapshot is requested.
 */
public final class ProfitLossTracker
{
    private static final int MAX_REALIZED_ENTRIES = 10000;
    private final Deque<Lot> openLots = new ArrayDeque<>();
    private final Deque<RealizedEntry> realizedEntries = new ArrayDeque<>();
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
            long profit = netProceeds - cost;
            realizedEntries.addLast(new RealizedEntry(profit, fill.getObservedAtEpochMillis()));
            while (realizedEntries.size() > MAX_REALIZED_ENTRIES)
            {
                realizedEntries.removeFirst();
            }

            lot.quantity -= matched;
            lot.totalCostGp -= cost;
            remaining -= matched;
            proceedsRemaining -= grossProceeds;
            if (lot.quantity == 0)
            {
                iterator.remove();
            }
        }
    }

    /**
     * Compatibility snapshot for a single item (or all lots when itemId is zero).
     * The timeframe filters realized P/L only; older unsold holdings remain unrealized.
     */
    public synchronized Snapshot snapshot(long nowMillis, long timeframeMillis,
                                          int itemId, Long currentInstantSellPrice)
    {
        long cutoff = timeframeMillis <= 0 ? Long.MIN_VALUE : nowMillis - timeframeMillis;
        long realized = realizedSince(cutoff);
        long unrealized = 0L;
        long trackedCost = 0L;
        long trackedQuantity = 0L;
        boolean hasPrice = currentInstantSellPrice != null && currentInstantSellPrice > 0;
        for (Lot lot : openLots)
        {
            if (itemId > 0 && lot.itemId != itemId)
            {
                continue;
            }
            trackedCost = safeAdd(trackedCost, lot.totalCostGp);
            trackedQuantity = safeAdd(trackedQuantity, lot.quantity);
            if (hasPrice)
            {
                long gross = safeMultiply(lot.quantity, currentInstantSellPrice);
                long tax = safeMultiply(MarketMath.calculateTax(currentInstantSellPrice), lot.quantity);
                long net = Math.max(0L, gross - tax);
                unrealized = safeAdd(unrealized, net - lot.totalCostGp);
            }
        }
        return new Snapshot(realized, unrealized, trackedCost, trackedQuantity,
            hasPrice, lastUpdatedAtMillis);
    }

    /**
     * Multi-item snapshot. Missing/stale prices are omitted from the unrealized
     * estimate rather than treated as zero or as a fabricated market value.
     */
    public synchronized Snapshot snapshot(long nowMillis, long timeframeMillis,
                                          Map<Integer, Long> currentInstantSellPrices)
    {
        long cutoff = timeframeMillis <= 0 ? Long.MIN_VALUE : nowMillis - timeframeMillis;
        long unrealized = 0L;
        long trackedCost = 0L;
        long trackedQuantity = 0L;
        boolean hasAnyPrice = false;
        boolean allLotsPriced = true;
        for (Lot lot : openLots)
        {
            trackedCost = safeAdd(trackedCost, lot.totalCostGp);
            trackedQuantity = safeAdd(trackedQuantity, lot.quantity);
            Long price = currentInstantSellPrices == null ? null : currentInstantSellPrices.get(lot.itemId);
            if (price != null && price > 0)
            {
                hasAnyPrice = true;
                long gross = safeMultiply(lot.quantity, price);
                long tax = safeMultiply(MarketMath.calculateTax(price), lot.quantity);
                unrealized = safeAdd(unrealized, Math.max(0L, gross - tax) - lot.totalCostGp);
            }
            else
            {
                allLotsPriced = false;
            }
        }
        return new Snapshot(realizedSince(cutoff), unrealized, trackedCost, trackedQuantity,
            hasAnyPrice && allLotsPriced, lastUpdatedAtMillis);
    }

    private long realizedSince(long cutoff)
    {
        long total = 0L;
        for (RealizedEntry entry : realizedEntries)
        {
            if (entry.observedAtMillis >= cutoff)
            {
                total = safeAdd(total, entry.profitGp);
            }
        }
        return total;
    }

    /** Returns aggregate open cost-basis positions for live downside monitoring. */
    public synchronized java.util.List<OpenPosition> getOpenPositions()
    {
        java.util.Map<Integer, OpenPosition> grouped = new java.util.HashMap<>();
        for (Lot lot : openLots)
        {
            OpenPosition prior = grouped.get(lot.itemId);
            if (prior == null)
            {
                grouped.put(lot.itemId, new OpenPosition(lot.itemId, lot.quantity, lot.totalCostGp));
            }
            else
            {
                prior.quantity += lot.quantity;
                prior.totalCostGp = safeAdd(prior.totalCostGp, lot.totalCostGp);
            }
        }
        return new java.util.ArrayList<>(grouped.values());
    }

    public static final class OpenPosition
    {
        private final int itemId;
        private int quantity;
        private long totalCostGp;
        private OpenPosition(int itemId, int quantity, long totalCostGp)
        {
            this.itemId = itemId;
            this.quantity = quantity;
            this.totalCostGp = totalCostGp;
        }
        public int getItemId() { return itemId; }
        public int getQuantity() { return quantity; }
        public long getTotalCostGp() { return totalCostGp; }
    }

    public synchronized void clear()
    {
        openLots.clear();
        realizedEntries.clear();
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

    private static final class RealizedEntry
    {
        private final long profitGp;
        private final long observedAtMillis;
        private RealizedEntry(long profitGp, long observedAtMillis)
        {
            this.profitGp = profitGp;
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
