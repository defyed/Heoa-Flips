package com.heoa.flips;

import org.junit.Test;
import static org.junit.Assert.*;

public class GeFillTrackerTest
{
    private GeFillTracker.OfferSnapshot offer(int itemId, long price, int total,
        int filled, long gp, GeFillTracker.Side side)
    {
        return new GeFillTracker.OfferSnapshot(itemId, price, total, filled, gp, side, true);
    }

    @Test
    public void startupSeedDoesNotCountExistingFill()
    {
        GeFillTracker tracker = new GeFillTracker();
        tracker.seed(0, offer(6685, 5000, 100, 25, 125000, GeFillTracker.Side.BUY));

        assertNull(tracker.observe(0,
            offer(6685, 5000, 100, 25, 125000, GeFillTracker.Side.BUY), 1000L));
    }

    @Test
    public void reportsOnlyNewPartialFill()
    {
        GeFillTracker tracker = new GeFillTracker();
        tracker.seed(2, offer(6685, 5000, 100, 10, 50000, GeFillTracker.Side.BUY));

        GeFillTracker.FillDelta fill = tracker.observe(2,
            offer(6685, 5000, 100, 18, 90000, GeFillTracker.Side.BUY), 2000L);

        assertNotNull(fill);
        assertEquals(6685, fill.getItemId());
        assertEquals(GeFillTracker.Side.BUY, fill.getSide());
        assertEquals(8, fill.getQuantity());
        assertEquals(40000L, fill.getTotalGp());
        assertEquals(5000L, fill.getAveragePrice());
        assertEquals(2000L, fill.getObservedAtEpochMillis());
    }

    @Test
    public void repeatedSnapshotDoesNotDuplicateFill()
    {
        GeFillTracker tracker = new GeFillTracker();
        tracker.seed(1, offer(100, 10, 20, 0, 0, GeFillTracker.Side.SELL));

        assertNotNull(tracker.observe(1,
            offer(100, 10, 20, 5, 50, GeFillTracker.Side.SELL), 1000L));
        assertNull(tracker.observe(1,
            offer(100, 10, 20, 5, 50, GeFillTracker.Side.SELL), 2000L));
    }

    @Test
    public void changedOfferEstablishesNewBaseline()
    {
        GeFillTracker tracker = new GeFillTracker();
        tracker.seed(0, offer(100, 10, 20, 5, 50, GeFillTracker.Side.BUY));

        assertNull(tracker.observe(0,
            offer(101, 12, 20, 3, 36, GeFillTracker.Side.BUY), 1000L));
        assertNotNull(tracker.observe(0,
            offer(101, 12, 20, 4, 48, GeFillTracker.Side.BUY), 2000L));
    }

    @Test
    public void emptySlotClearsPriorOffer()
    {
        GeFillTracker tracker = new GeFillTracker();
        tracker.seed(0, offer(100, 10, 20, 0, 0, GeFillTracker.Side.BUY));
        tracker.observe(0, new GeFillTracker.OfferSnapshot(
            100, 10, 20, 0, 0, GeFillTracker.Side.BUY, false), 1000L);

        assertNull(tracker.observe(0,
            offer(100, 10, 20, 1, 10, GeFillTracker.Side.BUY), 2000L));
    }

    @Test
    public void nonPositiveDeltasAreIgnoredAndBecomeNewBaseline()
    {
        GeFillTracker tracker = new GeFillTracker();
        tracker.seed(0, offer(100, 10, 20, 5, 50, GeFillTracker.Side.BUY));

        assertNull(tracker.observe(0,
            offer(100, 10, 20, 4, 40, GeFillTracker.Side.BUY), 1000L));
        assertNotNull(tracker.observe(0,
            offer(100, 10, 20, 6, 60, GeFillTracker.Side.BUY), 2000L));
    }
}
