package com.heoa.flips;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MarketMath
{
    private static final BigDecimal GE_TAX_RATE = new BigDecimal("0.02");
    private static final long GE_TAX_CAP = 5_000_000L;

    private MarketMath()
    {
    }

    public static long calculateTax(long salePrice)
    {
        if (salePrice < 50L)
        {
            return 0L;
        }

        long tax = BigDecimal.valueOf(salePrice)
            .multiply(GE_TAX_RATE)
            .setScale(0, RoundingMode.DOWN)
            .longValueExact();

        return Math.min(tax, GE_TAX_CAP);
    }

    public static long calculateNetProfit(long buyPrice, long sellPrice)
    {
        if (buyPrice < 0L || sellPrice < 0L)
        {
            throw new IllegalArgumentException("Prices cannot be negative.");
        }

        return sellPrice - calculateTax(sellPrice) - buyPrice;
    }
}
