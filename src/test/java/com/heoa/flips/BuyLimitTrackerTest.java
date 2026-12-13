package com.heoa.flips;

import java.io.File;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class BuyLimitTrackerTest
{
    private static final long FOUR_HOURS = 4L * 60L * 60L * 1000L;

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void unknownHistoryIsBlockedUntilFourHoursHavePassed()
    {
        BuyLimitTracker tracker = new BuyLimitTracker();
        tracker.startTracking(1_000L);
        assertFalse(tracker.isHistoryReady(1_000L));
        assertEquals(0L, tracker.getRemainingAllowance(100, 4151, 0L, 1_000L));
        assertTrue(tracker.isHistoryReady(1_000L + FOUR_HOURS));
        assertEquals(100L, tracker.getRemainingAllowance(100, 4151, 0L, 1_000L + FOUR_HOURS));
    }

    @Test
    public void laterPurchasesDoNotRestartTheFourHourWindow()
    {
        BuyLimitTracker tracker = new BuyLimitTracker();
        long start = FOUR_HOURS + 10_000L;
        tracker.startTracking(start - FOUR_HOURS);
        tracker.record(4151, 30L, start);
        tracker.record(4151, 20L, start + 60L * 60L * 1000L);
        assertEquals(50L, tracker.getRemainingAllowance(100, 4151, 0L,
            start + 2L * 60L * 60L * 1000L));
        assertEquals(100L, tracker.getRemainingAllowance(100, 4151, 0L,
            start + FOUR_HOURS));
    }

    @Test
    public void pendingBuyOffersReduceTheRemainingAllowance()
    {
        BuyLimitTracker tracker = new BuyLimitTracker();
        long now = FOUR_HOURS + 20_000L;
        tracker.startTracking(now - FOUR_HOURS);
        tracker.record(4151, 25L, now - 60_000L);
        assertEquals(55L, tracker.getRemainingAllowance(100, 4151, 20L, now));
    }

    @Test
    public void purchaseHistorySurvivesSaveAndLoad()
    {
        try
        {
            File file = temporaryFolder.newFile("buy-limits.properties");
            long now = FOUR_HOURS + 100_000L;
            BuyLimitTracker original = new BuyLimitTracker();
            original.startTracking(now - FOUR_HOURS);
            original.record(4151, 40L, now - 60_000L);
            original.saveTo(file);

            BuyLimitTracker restored = new BuyLimitTracker();
            restored.loadFrom(file, now);
            assertTrue(restored.isHistoryReady(now));
            assertEquals(60L, restored.getRemainingAllowance(100, 4151, 0L, now));
        }
        catch (Exception ex)
        {
            throw new AssertionError(ex);
        }
    }
}
