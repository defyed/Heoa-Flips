package com.heoa.flips;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProfitLossTrackerTest
{
    @Test
    public void marksObservedBuyAsUnrealizedAfterTax()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 995, GeFillTracker.Side.BUY,
            10, 10000, 1000, 1000L));
        ProfitLossTracker.Snapshot snapshot = tracker.snapshot(2000L, 60000L, 0, 1200L);
        assertEquals(10L, snapshot.getTrackedQuantity());
        assertEquals(10000L, snapshot.getTrackedCostGp());
        assertEquals(1760L, snapshot.getUnrealizedNetGp());
    }

    @Test
    public void realizesProfitWhenObservedSellMatchesTrackedBuy()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 995, GeFillTracker.Side.BUY,
            10, 10000, 1000, 1000L));
        tracker.record(new GeFillTracker.FillDelta(1, 995, GeFillTracker.Side.SELL,
            4, 4800, 1200, 2000L));
        ProfitLossTracker.Snapshot snapshot = tracker.snapshot(3000L, 60000L, 0, 1200L);
        assertEquals(704L, snapshot.getRealizedNetGp());
        assertEquals(6L, snapshot.getTrackedQuantity());
    }

    @Test
    public void ignoresUntrackedPreexistingInventoryOnSell()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(1, 995, GeFillTracker.Side.SELL,
            4, 4800, 1200, 2000L));
        assertEquals(0L, tracker.snapshot(3000L, 60000L, 0, 1200L).getRealizedNetGp());
    }

    @Test
    public void timeframeFiltersRealizedProfitButNotOlderUnsoldHoldings()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 995, GeFillTracker.Side.BUY,
            10, 10000, 1000, 1000L));
        tracker.record(new GeFillTracker.FillDelta(1, 995, GeFillTracker.Side.SELL,
            4, 4800, 1200, 2000L));

        ProfitLossTracker.Snapshot snapshot = tracker.snapshot(100000L, 1000L, 0, 1200L);
        assertEquals(0L, snapshot.getRealizedNetGp());
        assertEquals(6L, snapshot.getTrackedQuantity());
        assertEquals(6000L, snapshot.getTrackedCostGp());
        assertEquals(1056L, snapshot.getUnrealizedNetGp());
    }

    @Test
    public void multiItemSnapshotUsesEachItemsOwnSellReference()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 995, GeFillTracker.Side.BUY,
            10, 10000, 1000, 1000L));
        tracker.record(new GeFillTracker.FillDelta(1, 996, GeFillTracker.Side.BUY,
            5, 10000, 2000, 1000L));
        Map<Integer, Long> prices = new HashMap<>();
        prices.put(995, 1200L);
        prices.put(996, 1800L);

        ProfitLossTracker.Snapshot snapshot = tracker.snapshot(2000L, 60000L, prices);
        assertEquals(15L, snapshot.getTrackedQuantity());
        assertEquals(10000L, snapshot.getUnrealizedNetGp() + 0L + 0L); // 1,760 + (-1,180) is 580
    }

    @Test
    public void missingPriceDoesNotInventUnrealizedValue()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 995, GeFillTracker.Side.BUY,
            10, 10000, 1000, 1000L));
        ProfitLossTracker.Snapshot snapshot = tracker.snapshot(2000L, 60000L, Collections.emptyMap());
        assertEquals(0L, snapshot.getUnrealizedNetGp());
        assertFalse(snapshot.hasCurrentPrice());
    }
}
