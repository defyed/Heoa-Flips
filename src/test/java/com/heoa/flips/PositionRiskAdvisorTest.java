package com.heoa.flips;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class PositionRiskAdvisorTest
{
    @Test
    public void warnsWhenFreshInstantExitIsBelowCostAfterTax()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 20997, GeFillTracker.Side.BUY,
            1, 1000000000L, 1000000000L, 1000L));
        Map<Integer, Long> prices = new HashMap<>();
        prices.put(20997, 900000000L);

        java.util.List<PositionRiskAdvisor.Alert> alerts =
            PositionRiskAdvisor.evaluate(tracker.getOpenPositions(), prices);

        assertEquals(1, alerts.size());
        assertEquals(20997, alerts.get(0).getItemId());
        assertTrue(alerts.get(0).getEstimatedLossGp() > 100000000L);
        assertTrue(alerts.get(0).getLossPercent() > 10.0d);
    }

    @Test
    public void doesNotWarnWhenPositionIsProfitableOrPriceIsMissing()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 995, GeFillTracker.Side.BUY,
            10, 10000, 1000, 1000L));
        Map<Integer, Long> prices = new HashMap<>();
        prices.put(995, 1200L);
        assertTrue(PositionRiskAdvisor.evaluate(tracker.getOpenPositions(), prices).isEmpty());
        assertTrue(PositionRiskAdvisor.evaluate(tracker.getOpenPositions(), Collections.emptyMap()).isEmpty());
    }

    @Test
    public void ranksLargestEstimatedLossFirst()
    {
        ProfitLossTracker tracker = new ProfitLossTracker();
        tracker.record(new GeFillTracker.FillDelta(0, 1, GeFillTracker.Side.BUY, 1, 10000, 10000, 1));
        tracker.record(new GeFillTracker.FillDelta(1, 2, GeFillTracker.Side.BUY, 2, 50000, 25000, 1));
        Map<Integer, Long> prices = new HashMap<>();
        prices.put(1, 5000L);
        prices.put(2, 10000L);
        java.util.List<PositionRiskAdvisor.Alert> alerts =
            PositionRiskAdvisor.evaluate(tracker.getOpenPositions(), prices);
        assertEquals(2, alerts.size());
        assertEquals(2, alerts.get(0).getItemId());
    }
}
