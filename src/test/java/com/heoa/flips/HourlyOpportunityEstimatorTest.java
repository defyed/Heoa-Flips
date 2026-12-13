package com.heoa.flips;

import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HourlyOpportunityEstimatorTest
{
    @Test public void usesConservativeTwoSidedVolumeAndRiskShare()
    {
        MarketVolumeObservation volume = new MarketVolumeObservation(1, 10_000L,
            BigDecimal.TEN, BigDecimal.TEN, 2_000L, 1_000L);
        HourlyOpportunityEstimator.Estimate result = HourlyOpportunityEstimator.estimate(
            5_000L, 1_000L, volume, 10_100L, "High", 500L);
        assertTrue(result.isAvailable());
        assertEquals(50L, result.getEstimatedQuantity());
        assertEquals(250_000L, result.getEstimatedNetGp());
        assertEquals(1_000L, result.getBalancedVolume());
    }

    @Test public void refusesStaleOrMissingVolume()
    {
        MarketVolumeObservation stale = new MarketVolumeObservation(1, 1L,
            BigDecimal.TEN, BigDecimal.TEN, 100L, 100L);
        assertFalse(HourlyOpportunityEstimator.estimate(100L, 100L, stale,
            20_000L, "High", 100L).isAvailable());
        assertFalse(HourlyOpportunityEstimator.estimate(100L, 100L, null,
            20_000L, "High", 100L).isAvailable());
    }

    @Test public void capsByPlannedQuantityAndBuyLimit()
    {
        MarketVolumeObservation volume = new MarketVolumeObservation(1, 10_000L,
            BigDecimal.TEN, BigDecimal.TEN, 10_000L, 10_000L);
        HourlyOpportunityEstimator.Estimate result = HourlyOpportunityEstimator.estimate(
            2_000L, 80L, volume, 10_100L, "Medium", 25L);
        assertTrue(result.isAvailable());
        assertEquals(25L, result.getEstimatedQuantity());
        assertEquals(50_000L, result.getEstimatedNetGp());
    }
}
