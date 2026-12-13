package com.heoa.flips;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class BuyLimitPlannerTest
{
    @Test
    public void staysWithinCurrentWindowWhenHorizonEndsBeforeReset()
    {
        assertEquals(3000L, BuyLimitPlanner.maximumQuantity(5000, 2000,
            3L * 60L * 60L * 1000L, 2L * 60L * 60L * 1000L));
    }

    @Test
    public void includesOneNewAllowanceWhenHorizonCrossesOneReset()
    {
        assertEquals(13000L, BuyLimitPlanner.maximumQuantity(5000, 2000,
            60L * 60L * 1000L, 8L * 60L * 60L * 1000L));
    }

    @Test
    public void includesTwoNewAllowancesWhenHorizonCrossesTwoResets()
    {
        assertEquals(18000L, BuyLimitPlanner.maximumQuantity(5000, 2000,
            60L * 60L * 1000L, 12L * 60L * 60L * 1000L));
    }

    @Test
    public void resetExactlyAtHorizonEndDoesNotAddAllowance()
    {
        assertEquals(3000L, BuyLimitPlanner.maximumQuantity(5000, 2000,
            4L * 60L * 60L * 1000L, 4L * 60L * 60L * 1000L));
    }

    @Test
    public void unknownOrInvalidLimitFailsClosed()
    {
        assertEquals(0L, BuyLimitPlanner.maximumQuantity(null, 0, 0, 8L * 60L * 60L * 1000L));
        assertEquals(0L, BuyLimitPlanner.maximumQuantity(0, 0, 0, 8L * 60L * 60L * 1000L));
        assertEquals(0L, BuyLimitPlanner.maximumQuantity(5000, 6000, 0, 8L * 60L * 60L * 1000L));
        assertEquals(0L, BuyLimitPlanner.maximumQuantity(5000, 0, -1, 8L * 60L * 60L * 1000L));
    }

    @Test
    public void handlesLongHorizonsWithoutOverflow()
    {
        assertEquals(Long.MAX_VALUE, BuyLimitPlanner.maximumQuantity(Integer.MAX_VALUE,
            0, 0, Long.MAX_VALUE));
    }
}
