package com.heoa.flips;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Local-only snapshot of inventory, equipped items, and the most recently observed bank. */
public final class OwnedItemTracker
{
    private Map<Integer, Integer> inventory = Collections.emptyMap();
    private Map<Integer, Integer> equipment = Collections.emptyMap();
    private Map<Integer, Integer> bank = Collections.emptyMap();
    private long bankSnapshotAtMillis;
    private boolean bankSnapshotLoaded;

    public synchronized void update(Kind kind, Map<Integer, Integer> quantities, long observedAtMillis)
    {
        Map<Integer, Integer> safe = quantities == null
            ? Collections.emptyMap()
            : Collections.unmodifiableMap(new HashMap<>(quantities));
        switch (kind)
        {
            case INVENTORY:
                inventory = safe;
                break;
            case EQUIPMENT:
                equipment = safe;
                break;
            case BANK:
                bank = safe;
                bankSnapshotAtMillis = observedAtMillis;
                bankSnapshotLoaded = true;
                break;
            default:
                throw new IllegalArgumentException("Unknown item container.");
        }
    }

    /** Cash physically in the player's inventory; excludes bank and equipment snapshots. */
    public synchronized int getInventoryQuantity(int itemId)
    {
        return Math.max(0, inventory.getOrDefault(itemId, 0));
    }

    public synchronized Map<Integer, Integer> getCombinedQuantities()
    {
        Map<Integer, Integer> combined = new HashMap<>();
        merge(combined, inventory);
        merge(combined, equipment);
        merge(combined, bank);
        return Collections.unmodifiableMap(combined);
    }

    public synchronized boolean hasBankSnapshot()
    {
        return bankSnapshotLoaded;
    }

    public synchronized long getBankSnapshotAtMillis()
    {
        return bankSnapshotAtMillis;
    }

    public synchronized void clear()
    {
        inventory = Collections.emptyMap();
        equipment = Collections.emptyMap();
        bank = Collections.emptyMap();
        bankSnapshotAtMillis = 0L;
        bankSnapshotLoaded = false;
    }

    private static void merge(Map<Integer, Integer> target, Map<Integer, Integer> source)
    {
        for (Map.Entry<Integer, Integer> entry : source.entrySet())
        {
            int current = target.getOrDefault(entry.getKey(), 0);
            int incoming = Math.max(0, entry.getValue());
            target.put(entry.getKey(), Integer.MAX_VALUE - current < incoming
                ? Integer.MAX_VALUE : current + incoming);
        }
    }

    public enum Kind { INVENTORY, EQUIPMENT, BANK }
}
