package com.heoa.flips;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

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
        record(fill, null);
    }

    public synchronized void record(GeFillTracker.FillDelta fill, String itemName)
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
                : proportionalShare(lot.totalCostGp, matched, lot.quantity);
            long grossProceeds = matched == remaining ? proceedsRemaining
                : proportionalShare(proceedsRemaining, matched, remaining);
            // GE offer cumulative GP is the trade value before the seller's tax.
            // Apply the item-specific per-unit tax once to estimate the seller's net proceeds.
            long averageSalePrice = grossProceeds / matched;
            long tax = safeMultiply(MarketMath.calculateTax(averageSalePrice, itemName), matched);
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
            hasPrice, lastUpdatedAtMillis, realizedCountSince(cutoff));
    }

    /**
     * Multi-item snapshot. Missing/stale prices are omitted from the unrealized
     * estimate rather than treated as zero or as a fabricated market value.
     */
    public synchronized Snapshot snapshot(long nowMillis, long timeframeMillis,
                                          Map<Integer, Long> currentInstantSellPrices)
    {
        return snapshot(nowMillis, timeframeMillis, currentInstantSellPrices, java.util.Collections.emptyMap());
    }

    public synchronized Snapshot snapshot(long nowMillis, long timeframeMillis,
                                          Map<Integer, Long> currentInstantSellPrices,
                                          Map<Integer, String> itemNames)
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
                String itemName = itemNames == null ? null : itemNames.get(lot.itemId);
                long tax = safeMultiply(MarketMath.calculateTax(price, itemName), lot.quantity);
                unrealized = safeAdd(unrealized, Math.max(0L, gross - tax) - lot.totalCostGp);
            }
            else
            {
                allLotsPriced = false;
            }
        }
        return new Snapshot(realizedSince(cutoff), unrealized, trackedCost, trackedQuantity,
            hasAnyPrice && allLotsPriced, lastUpdatedAtMillis, realizedCountSince(cutoff));
    }

    private int realizedCountSince(long cutoff)
    {
        int count = 0;
        for (RealizedEntry entry : realizedEntries)
            if (entry.observedAtMillis >= cutoff) count++;
        return count;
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


    /** Saves the local ledger atomically so a crash cannot leave a half-written file. */
    public synchronized void saveTo(File file) throws IOException
    {
        if (file == null) throw new IOException("Ledger path is missing");
        Path target = file.toPath();
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        Properties properties = new Properties();
        properties.setProperty("version", "1");
        properties.setProperty("lastUpdatedAtMillis", Long.toString(lastUpdatedAtMillis));
        properties.setProperty("lot.count", Integer.toString(openLots.size()));
        int index = 0;
        for (Lot lot : openLots)
        {
            String prefix = "lot." + index++ + ".";
            properties.setProperty(prefix + "itemId", Integer.toString(lot.itemId));
            properties.setProperty(prefix + "quantity", Integer.toString(lot.quantity));
            properties.setProperty(prefix + "costGp", Long.toString(lot.totalCostGp));
            properties.setProperty(prefix + "observedAtMillis", Long.toString(lot.observedAtMillis));
        }
        properties.setProperty("realized.count", Integer.toString(realizedEntries.size()));
        index = 0;
        for (RealizedEntry entry : realizedEntries)
        {
            String prefix = "realized." + index++ + ".";
            properties.setProperty(prefix + "profitGp", Long.toString(entry.profitGp));
            properties.setProperty(prefix + "observedAtMillis", Long.toString(entry.observedAtMillis));
        }
        Path temp = Files.createTempFile(parent == null ? target.toAbsolutePath().getParent() : parent,
            "heoa-ledger-", ".tmp");
        try
        {
            try (FileOutputStream output = new FileOutputStream(temp.toFile()))
            {
                properties.store(output, "Heoa-Flips local trade ledger; do not share this file");
                output.getFD().sync();
            }
            try
            {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            catch (java.nio.file.AtomicMoveNotSupportedException ex)
            {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        finally
        {
            Files.deleteIfExists(temp);
        }
    }

    /** Loads a complete validated ledger. A corrupt file leaves current data untouched. */
    public synchronized boolean loadFrom(File file) throws IOException
    {
        if (file == null || !file.isFile()) return false;
        Properties properties = new Properties();
        try (FileInputStream input = new FileInputStream(file))
        {
            properties.load(input);
        }
        if (!"1".equals(properties.getProperty("version"))) return false;
        Deque<Lot> loadedLots = new ArrayDeque<>();
        Deque<RealizedEntry> loadedRealized = new ArrayDeque<>();
        try
        {
            int lotCount = parseCount(properties, "lot.count", 100000);
            for (int i = 0; i < lotCount; i++)
            {
                String prefix = "lot." + i + ".";
                int itemId = Integer.parseInt(properties.getProperty(prefix + "itemId"));
                int quantity = Integer.parseInt(properties.getProperty(prefix + "quantity"));
                long cost = Long.parseLong(properties.getProperty(prefix + "costGp"));
                long observed = Long.parseLong(properties.getProperty(prefix + "observedAtMillis"));
                if (itemId <= 0 || quantity <= 0 || cost <= 0 || observed < 0) return false;
                loadedLots.addLast(new Lot(itemId, quantity, cost, observed));
            }
            int realizedCount = parseCount(properties, "realized.count", MAX_REALIZED_ENTRIES);
            for (int i = 0; i < realizedCount; i++)
            {
                String prefix = "realized." + i + ".";
                long profit = Long.parseLong(properties.getProperty(prefix + "profitGp"));
                long observed = Long.parseLong(properties.getProperty(prefix + "observedAtMillis"));
                if (observed < 0) return false;
                loadedRealized.addLast(new RealizedEntry(profit, observed));
            }
            long updated = Long.parseLong(properties.getProperty("lastUpdatedAtMillis", "0"));
            if (updated < 0) return false;
            openLots.clear();
            openLots.addAll(loadedLots);
            realizedEntries.clear();
            realizedEntries.addAll(loadedRealized);
            lastUpdatedAtMillis = updated;
            return true;
        }
        catch (RuntimeException ex)
        {
            return false;
        }
    }

    private static int parseCount(Properties properties, String key, int maximum)
    {
        int count = Integer.parseInt(properties.getProperty(key));
        if (count < 0 || count > maximum) throw new IllegalArgumentException("Invalid ledger count");
        return count;
    }

    public synchronized void clear()
    {
        openLots.clear();
        realizedEntries.clear();
        lastUpdatedAtMillis = 0L;
    }

    private static long proportionalShare(long total, long part, long whole)
    {
        if (total <= 0L || part <= 0L || whole <= 0L) return 0L;
        if (part >= whole) return total;
        long quotient = total / whole;
        long remainder = total % whole;
        return safeAdd(safeMultiply(quotient, part), (remainder * part) / whole);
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
        private final int realizedFillCount;
        private Snapshot(long realizedNetGp, long unrealizedNetGp, long trackedCostGp,
                         long trackedQuantity, boolean hasCurrentPrice, long lastUpdatedAtMillis,
                         int realizedFillCount)
        {
            this.realizedNetGp = realizedNetGp;
            this.unrealizedNetGp = unrealizedNetGp;
            this.trackedCostGp = trackedCostGp;
            this.trackedQuantity = trackedQuantity;
            this.hasCurrentPrice = hasCurrentPrice;
            this.lastUpdatedAtMillis = lastUpdatedAtMillis;
            this.realizedFillCount = realizedFillCount;
        }
        public long getRealizedNetGp() { return realizedNetGp; }
        public long getUnrealizedNetGp() { return unrealizedNetGp; }
        public long getTrackedCostGp() { return trackedCostGp; }
        public long getTrackedQuantity() { return trackedQuantity; }
        public boolean hasCurrentPrice() { return hasCurrentPrice; }
        public long getLastUpdatedAtMillis() { return lastUpdatedAtMillis; }
        public int getRealizedFillCount() { return realizedFillCount; }
    }
}
