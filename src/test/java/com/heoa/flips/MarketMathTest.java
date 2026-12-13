package com.heoa.flips;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class MarketMathTest
{
    @Test
    public void noTaxBelowFiftyGp()
    {
        assertEquals(0L, MarketMath.calculateTax(49L));
    }

    @Test
    public void taxRoundsDown()
    {
        assertEquals(1L, MarketMath.calculateTax(99L));
        assertEquals(2L, MarketMath.calculateTax(149L));
    }

    @Test
    public void taxIsCappedAtFiveMillion()
    {
        assertEquals(5_000_000L, MarketMath.calculateTax(1_000_000_000L));
    }

    @Test
    public void netProfitIncludesTax()
    {
        assertEquals(8_000L, MarketMath.calculateNetProfit(100_000L, 110_000L));
    }
}
