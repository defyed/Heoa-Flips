package com.heoa.flips;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OwnedItemTrackerTest
{
    @Test
    public void combinesInventoryEquipmentAndBankQuantities()
    {
        OwnedItemTracker tracker = new OwnedItemTracker();
        tracker.update(OwnedItemTracker.Kind.INVENTORY, Collections.singletonMap(4151, 2), 100L);
        tracker.update(OwnedItemTracker.Kind.EQUIPMENT, Collections.singletonMap(4151, 1), 100L);
        tracker.update(OwnedItemTracker.Kind.BANK, Collections.singletonMap(4151, 10), 200L);
        assertEquals(Integer.valueOf(13), tracker.getCombinedQuantities().get(4151));
        assertTrue(tracker.hasBankSnapshot());
        assertEquals(200L, tracker.getBankSnapshotAtMillis());
    }

    @Test
    public void clearRemovesAllLocalSnapshots()
    {
        OwnedItemTracker tracker = new OwnedItemTracker();
        tracker.update(OwnedItemTracker.Kind.BANK, Collections.singletonMap(4151, 10), 200L);
        tracker.clear();
        assertTrue(tracker.getCombinedQuantities().isEmpty());
        assertFalse(tracker.hasBankSnapshot());
    }

    @Test
    public void mergedQuantitiesSaturateInsteadOfOverflowing()
    {
        OwnedItemTracker tracker = new OwnedItemTracker();
        Map<Integer, Integer> first = new HashMap<>();
        first.put(4151, Integer.MAX_VALUE);
        tracker.update(OwnedItemTracker.Kind.INVENTORY, first, 100L);
        tracker.update(OwnedItemTracker.Kind.EQUIPMENT, Collections.singletonMap(4151, 10), 100L);
        assertEquals(Integer.valueOf(Integer.MAX_VALUE), tracker.getCombinedQuantities().get(4151));
    }
}
