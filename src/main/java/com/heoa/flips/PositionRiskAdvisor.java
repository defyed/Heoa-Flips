package com.heoa.flips;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Evaluates open, cost-basis-known positions against a conservative instant-sell
 * reference. This is a decision aid, not an automatic GE order executor.
 */
public final class PositionRiskAdvisor
{
    private PositionRiskAdvisor() { }

    public static List<Alert> evaluate(List<ProfitLossTracker.OpenPosition> positions,
                                       Map<Integer, Long> instantSellPrices)
    {
        if (positions == null || positions.isEmpty() || instantSellPrices == null)
        {
            return Collections.emptyList();
        }
        List<Alert> alerts = new ArrayList<>();
        for (ProfitLossTracker.OpenPosition position : positions)
        {
            Long price = instantSellPrices.get(position.getItemId());
            if (price == null || price <= 0L || position.getQuantity() <= 0
                || position.getTotalCostGp() <= 0L)
            {
                continue;
            }
            long gross = multiply(price, position.getQuantity());
            long tax = multiply(MarketMath.calculateTax(price), position.getQuantity());
            long estimatedNet = Math.max(0L, gross - tax);
            long loss = position.getTotalCostGp() - estimatedNet;
            if (loss <= 0L)
            {
                continue;
            }
            double lossPercent = 100.0d * loss / position.getTotalCostGp();
            alerts.add(new Alert(position.getItemId(), position.getQuantity(),
                position.getTotalCostGp(), estimatedNet, loss, lossPercent));
        }
        alerts.sort((a, b) -> Long.compare(b.estimatedLossGp, a.estimatedLossGp));
        return alerts;
    }

    private static long multiply(long a, long b)
    {
        return a <= 0L || b <= 0L ? 0L : a > Long.MAX_VALUE / b ? Long.MAX_VALUE : a * b;
    }

    public static final class Alert
    {
        private final int itemId;
        private final int quantity;
        private final long costGp;
        private final long estimatedExitGp;
        private final long estimatedLossGp;
        private final double lossPercent;

        private Alert(int itemId, int quantity, long costGp, long estimatedExitGp,
                      long estimatedLossGp, double lossPercent)
        {
            this.itemId = itemId;
            this.quantity = quantity;
            this.costGp = costGp;
            this.estimatedExitGp = estimatedExitGp;
            this.estimatedLossGp = estimatedLossGp;
            this.lossPercent = lossPercent;
        }
        public int getItemId() { return itemId; }
        public int getQuantity() { return quantity; }
        public long getCostGp() { return costGp; }
        public long getEstimatedExitGp() { return estimatedExitGp; }
        public long getEstimatedLossGp() { return estimatedLossGp; }
        public double getLossPercent() { return lossPercent; }
    }
}
