package com.heoa.flips;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class OfferAdvisorTest
{
    private MarketObservation market(long high, long highTime, long low, long lowTime)
    {
        return new MarketObservation(4151, high, highTime, low, lowTime);
    }

    @Test
    public void flagsBuyOfferAboveRecentTradeRange()
    {
        OfferAdvisor.Advice advice = OfferAdvisor.evaluate(4151, OfferAdvisor.Side.BUY,
            110L, market(100L, 1000L, 90L, 1000L), null, 1000L);
        assertEquals(OfferAdvisor.Action.BUY_PRICE_ABOVE_RECENT_RANGE, advice.getAction());
    }

    @Test
    public void flagsSellOfferBelowRecentTradeRange()
    {
        OfferAdvisor.Advice advice = OfferAdvisor.evaluate(4151, OfferAdvisor.Side.SELL,
            80L, market(100L, 1000L, 90L, 1000L), null, 1000L);
        assertEquals(OfferAdvisor.Action.SELL_PRICE_BELOW_RECENT_RANGE, advice.getAction());
    }

    @Test
    public void staleDataNeverProducesRepricingAdvice()
    {
        OfferAdvisor.Advice advice = OfferAdvisor.evaluate(4151, OfferAdvisor.Side.BUY,
            95L, market(100L, 700L, 90L, 700L), null, 1000L);
        assertEquals(OfferAdvisor.Action.WAIT_FOR_FRESH_DATA, advice.getAction());
    }

    @Test
    public void sellPressureWarnsBeforeChangingBuyOffer()
    {
        MarketActivityAnalyzer analyzer = new MarketActivityAnalyzer();
        for (int i = 0; i < 6; i++)
        {
            analyzer.observe(new MarketVolumeObservation(4151, 100L + i, null, null, 10L, 10L));
        }
        analyzer.observe(new MarketVolumeObservation(4151, 106L, null, null, 10L, 100L));
        MarketActivityAnalyzer.Signal pressure = analyzer.getLatestSignal(4151);
        OfferAdvisor.Advice advice = OfferAdvisor.evaluate(4151, OfferAdvisor.Side.BUY,
            95L, market(100L, 1000L, 90L, 1000L), pressure, 1000L);
        assertEquals(OfferAdvisor.Action.REVIEW_BUY_RISK, advice.getAction());
    }
}
