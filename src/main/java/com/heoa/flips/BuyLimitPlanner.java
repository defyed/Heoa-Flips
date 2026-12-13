package com.heoa.flips;

/**
 * Conservative arithmetic for a single OSRS Grand Exchange buy-limit group.
 *
 * The caller must supply a verified limit and an accurate current-window
 * allowance. Unknown or invalid inputs intentionally produce zero.
 */
public final class BuyLimitPlanner
{
    public static final long RESET_INTERVAL_MILLIS = 4L * 60L * 60L * 1000L;

    private BuyLimitPlanner()
    {
    }

    /**
     * Calculates the maximum theoretical quantity that can be purchased before
     * the selected horizon ends, assuming the remaining current allowance can
     * be filled immediately and each later reset can also be fully used.
     *
     * This is a ceiling, not a fill forecast. The caller must separately account
     * for expected time to first fill, liquidity, capital and connected limits.
     *
     * @param verifiedLimit verified four-hour limit; null/zero/negative means unknown
     * @param purchasedInCurrentWindow quantity already purchased in current window
     * @param millisUntilReset time until the current window resets
     * @param horizonMillis selected user timeframe in milliseconds
     * @return theoretical maximum quantity, or zero when inputs are unknown/invalid
     */
    public static long maximumQuantity(Integer verifiedLimit,
                                       long purchasedInCurrentWindow,
                                       long millisUntilReset,
                                       long horizonMillis)
    {
        if (verifiedLimit == null || verifiedLimit <= 0
            || purchasedInCurrentWindow < 0
            || purchasedInCurrentWindow > verifiedLimit
            || millisUntilReset < 0
            || millisUntilReset > RESET_INTERVAL_MILLIS
            || horizonMillis <= 0)
        {
            return 0L;
        }

        long remaining = verifiedLimit.longValue() - purchasedInCurrentWindow;
        long resetsBeforeHorizon = 0L;

        // A reset exactly at the horizon's end is not useful: there is no time
        // left in the selected window to place and fill another purchase.
        if (millisUntilReset < horizonMillis)
        {
            long timeAfterFirstReset = horizonMillis - millisUntilReset - 1L;
            resetsBeforeHorizon = 1L + timeAfterFirstReset / RESET_INTERVAL_MILLIS;
        }

        if (resetsBeforeHorizon == 0L)
        {
            return remaining;
        }

        if (resetsBeforeHorizon > (Long.MAX_VALUE - remaining) / verifiedLimit.longValue())
        {
            return Long.MAX_VALUE;
        }

        return remaining + resetsBeforeHorizon * verifiedLimit.longValue();
    }
}
