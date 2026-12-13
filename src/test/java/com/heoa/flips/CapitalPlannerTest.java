package com.heoa.flips;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class CapitalPlannerTest
{
    @Test
    public void reservesAtLeastTwentyPercent()
    {
        CapitalPlanner.Plan plan = CapitalPlanner.plan(1_000_000_000L, 8,
            CapitalPlanner.Risk.AGGRESSIVE, 100_000L, null);
        assertEquals(200_000_000L, plan.getReserveGp());
        assertEquals(100_000_000L, plan.getCapitalGp());
    }

    @Test
    public void respectsBuyLimit()
    {
        CapitalPlanner.Plan plan = CapitalPlanner.plan(1_000_000_000L, 8,
            CapitalPlanner.Risk.BALANCED, 10_000L, 25);
        assertEquals(25L, plan.getQuantity());
        assertEquals(250_000L, plan.getCapitalGp());
    }

    @Test
    public void smallerBankrollAndHighPriceCanProduceZeroSize()
    {
        CapitalPlanner.Plan plan = CapitalPlanner.plan(1_000L, 8,
            CapitalPlanner.Risk.BALANCED, 10_000L, 100);
        assertEquals(0L, plan.getQuantity());
        assertEquals(0L, plan.getCapitalGp());
    }

    @Test
    public void handlesMaximumLongBankrollWithoutOverflow()
    {
        CapitalPlanner.Plan plan = CapitalPlanner.plan(Long.MAX_VALUE, 8,
            CapitalPlanner.Risk.AGGRESSIVE, 1L, null);
        assertEquals(Long.MAX_VALUE / 10L, plan.getQuantity());
        assertEquals(plan.getQuantity(), plan.getCapitalGp());
    }

    @Test
    public void rejectsMoreThanEightSlots()
    {
        CapitalPlanner.Plan plan = CapitalPlanner.plan(1_000_000L, 9,
            CapitalPlanner.Risk.BALANCED, 100L, null);
        assertEquals(0L, plan.getQuantity());
    }
}
