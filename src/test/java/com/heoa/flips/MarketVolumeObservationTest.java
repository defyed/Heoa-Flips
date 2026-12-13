package com.heoa.flips;

import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MarketVolumeObservationTest
{
    @Test
    public void combinesObservedBuyAndSellVolume()
    {
        MarketVolumeObservation observation = new MarketVolumeObservation(
            4151, 1_800_000_000L, new BigDecimal("100.5"), new BigDecimal("99.5"), 120L, 80L);
        assertEquals(200L, observation.getTotalObservedVolume());
        assertTrue(observation.hasVolumeData());
        assertEquals(new BigDecimal("100.5"), observation.getAverageHighPrice());
    }

    @Test
    public void missingAndNegativeVolumesDoNotCreateActivity()
    {
        MarketVolumeObservation missing = new MarketVolumeObservation(1, null, null, null, null, null);
        MarketVolumeObservation negative = new MarketVolumeObservation(2, null, null, null, -5L, -1L);
        assertEquals(0L, missing.getTotalObservedVolume());
        assertFalse(missing.hasVolumeData());
        assertEquals(0L, negative.getTotalObservedVolume());
        assertFalse(negative.hasVolumeData());
    }

    @Test
    public void totalVolumeSaturatesInsteadOfOverflowing()
    {
        MarketVolumeObservation observation = new MarketVolumeObservation(
            1, null, null, null, Long.MAX_VALUE, 10L);
        assertEquals(Long.MAX_VALUE, observation.getTotalObservedVolume());
    }
}
