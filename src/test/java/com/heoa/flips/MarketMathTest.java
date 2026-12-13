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
        assertEquals(7_800L, MarketMath.calculateNetProfit(100_000L, 110_000L));
        assertEquals(0L, MarketMath.calculateTax(10_000L, "Old school bond"));
        assertEquals(0L, MarketMath.calculateTax(10_000L, "Lobster"));
        assertEquals(0L, MarketMath.calculateTax(10_000L, "Energy potion(4)"));
        assertEquals(0L, MarketMath.calculateTax(10_000L, "Games necklace(8)"));
        assertEquals(200L, MarketMath.calculateTax(10_000L, "Abyssal whip"));
        assertEquals(5_000_000L, MarketMath.calculateTax(500_000_000L, "Abyssal whip"));
        assertEquals(0L, MarketMath.calculateTax(500_000_000L, "Old school bond"));
        assertEquals(0L, MarketMath.calculateTax(10_000L, "Ardougne teleport (tablet)"));
        assertEquals(0L, MarketMath.calculateTax(10_000L, "Ring of dueling(8)"));
    }
}
