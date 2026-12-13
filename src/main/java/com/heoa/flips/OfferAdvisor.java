package com.heoa.flips;

/**
 * Compares a user's active GE offer with recent completed-trade references.
 * Advice is informational only: public prices are not an order book.
 */
public final class OfferAdvisor
{
    private static final int MINIMUM_NET_MARGIN_PERCENT = 2;

    private OfferAdvisor()
    {
    }

    public static Advice evaluate(int itemId, Side side, long offerPrice,
                                  MarketObservation market,
                                  MarketActivityAnalyzer.Signal activity,
                                  long nowEpochSeconds)
    {
        return evaluate(itemId, null, side, offerPrice, market, activity, nowEpochSeconds);
    }

    public static Advice evaluate(int itemId, String itemName, Side side, long offerPrice,
                                  MarketObservation market,
                                  MarketActivityAnalyzer.Signal activity,
                                  long nowEpochSeconds)
    {
        if (itemId <= 0 || side == null || offerPrice <= 0L)
        {
            return new Advice(Action.CHECK_INPUT, "Offer details are incomplete.");
        }
        if (market == null || !market.isBuyFresh(nowEpochSeconds) || !market.isSellFresh(nowEpochSeconds)
            || market.getInstantBuyPrice() == null || market.getInstantSellPrice() == null)
        {
            return new Advice(Action.WAIT_FOR_FRESH_DATA,
                "One or both market price references are missing or stale. Do not reprice from old data.");
        }

        long lowReference = market.getInstantSellPrice();
        long highReference = market.getInstantBuyPrice();
        if (lowReference <= 0L || highReference <= 0L || highReference < lowReference)
        {
            return new Advice(Action.WAIT_FOR_FRESH_DATA, "Market price references are invalid or crossed.");
        }

        if (side == Side.BUY)
        {
            if (activity != null
                && activity.getLevel() == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY)
            {
                return new Advice(Action.REVIEW_BUY_RISK,
                    "Heavy sell-side activity detected. Review price risk before increasing this buy offer.");
            }
            if (offerPrice > highReference)
            {
                return new Advice(Action.BUY_PRICE_ABOVE_RECENT_RANGE,
                    "Your buy offer is above the latest high-side trade reference; do not raise it further.");
            }
            if (offerPrice < lowReference)
            {
                long estimatedNetPerItem = MarketMath.calculateNetProfit(
                    lowReference, highReference, itemName);
                long minimumNetPerItem = Math.max(1L,
                    lowReference / (100L / MINIMUM_NET_MARGIN_PERCENT)
                        + (lowReference % (100L / MINIMUM_NET_MARGIN_PERCENT) == 0L ? 0L : 1L));
                if (estimatedNetPerItem >= minimumNetPerItem)
                {
                    return new Advice(Action.BUY_REPRICE_SUGGESTED,
                        "A higher buy price may be worth reviewing: the recent low/high references still clear a 2% after-tax margin. This is not an order-book quote or a fill guarantee.",
                        lowReference);
                }
                return new Advice(Action.BUY_PRICE_BELOW_RECENT_RANGE,
                    "Your buy offer is below the latest low-side trade reference, but the observed spread does not clear the 2% after-tax safety margin. Do not raise it on this data.");
            }
        }
        else
        {
            if (activity != null
                && activity.getLevel() == MarketActivityAnalyzer.Level.HEAVY_SELL_ACTIVITY)
            {
                return new Advice(Action.REVIEW_SELL_PRESSURE,
                    "Heavy sell-side activity detected. Review the exit plan; do not automatically undercut.");
            }
            if (offerPrice < lowReference)
            {
                return new Advice(Action.SELL_PRICE_BELOW_RECENT_RANGE,
                    "Your sell offer is below the latest low-side trade reference; check that you are not selling too cheaply.");
            }
            if (offerPrice > highReference)
            {
                return new Advice(Action.SELL_PRICE_ABOVE_RECENT_RANGE,
                    "Your sell offer is above the latest high-side trade reference; a slower fill is possible.");
            }
        }

        return new Advice(Action.WITHIN_RECENT_RANGE,
            "Offer price is within the latest observed trade range. This does not guarantee a fill.");
    }

    public enum Side { BUY, SELL }

    public enum Action
    {
        CHECK_INPUT,
        WAIT_FOR_FRESH_DATA,
        REVIEW_BUY_RISK,
        REVIEW_SELL_PRESSURE,
        BUY_PRICE_ABOVE_RECENT_RANGE,
        BUY_PRICE_BELOW_RECENT_RANGE,
        BUY_REPRICE_SUGGESTED,
        SELL_PRICE_ABOVE_RECENT_RANGE,
        SELL_PRICE_BELOW_RECENT_RANGE,
        WITHIN_RECENT_RANGE
    }

    public static final class Advice
    {
        private final Action action;
        private final String explanation;
        private final Long suggestedPrice;

        private Advice(Action action, String explanation)
        {
            this(action, explanation, null);
        }

        private Advice(Action action, String explanation, Long suggestedPrice)
        {
            this.action = action;
            this.explanation = explanation;
            this.suggestedPrice = suggestedPrice;
        }

        public Action getAction() { return action; }
        public String getExplanation() { return explanation; }
        public Long getSuggestedPrice() { return suggestedPrice; }
    }
}
