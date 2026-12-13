package com.heoa.flips;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MarketObservationTest
{
    private static final long NOW = 1_800_000_000L;

    @Test
    public void freshSidesAreCheckedIndependently()
    {
        MarketObservation observation = new MarketObservation(1, 100L, NOW - 30L, 95L, NOW - 400L);
        assertTrue(observation.isBuyFresh(NOW));
        assertFalse(observation.isSellFresh(NOW));
    }

    @Test
    public void missingOrFutureTimestampsAreNotFresh()
    {
        MarketObservation observation = new MarketObservation(1, 100L, null, 95L, NOW + 10L);
        assertFalse(observation.isBuyFresh(NOW));
        assertFalse(observation.isSellFresh(NOW));
        assertEquals(Long.MAX_VALUE, observation.getBuyAgeSeconds(NOW));
    }

    @Test
    public void zeroOrNegativePricesAreNeverFresh()
    {
        MarketObservation observation = new MarketObservation(1, 0L, NOW - 1L, -5L, NOW - 1L);
        assertFalse(observation.isBuyFresh(NOW));
        assertFalse(observation.isSellFresh(NOW));
    }

    @Test
    public void exactlyThreeMinutesIsFreshButOlderIsStale()
    {
        MarketObservation observation = new MarketObservation(1, 100L, NOW - 180L, 95L, NOW - 181L);
        assertTrue(observation.isBuyFresh(NOW));
        assertFalse(observation.isSellFresh(NOW));
    }
}
