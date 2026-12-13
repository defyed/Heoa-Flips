package com.heoa.flips;

/** Conservative hourly estimate based on completed public volume, not open offers. */
public final class HourlyOpportunityEstimator
{
    private static final long MAX_VOLUME_AGE_SECONDS = 7200L;
    private HourlyOpportunityEstimator() { }

    public static Estimate estimate(long netGpPerItem, long plannedQuantity,
                                    MarketVolumeObservation volume, long nowEpochSeconds,
                                    String risk, long remainingBuyLimitPerHour)
    {
        if (netGpPerItem <= 0L) return Estimate.unavailable("no positive after-tax margin");
        if (plannedQuantity <= 0L) return Estimate.unavailable("capital, GE slots, or buy-limit allowance unavailable");
        if (volume == null || volume.getTimestamp() == null) return Estimate.unavailable("no hourly volume data");
        long age = nowEpochSeconds - volume.getTimestamp();
        if (age < 0L || age > MAX_VOLUME_AGE_SECONDS) return Estimate.unavailable("hourly volume is stale");
        Long high = volume.getHighPriceVolume();
        Long low = volume.getLowPriceVolume();
        if (high == null || low == null || high < 0L || low < 0L)
            return Estimate.unavailable("incomplete two-sided volume data");
        long balancedVolume = Math.min(high, low);
        if (balancedVolume <= 0L) return Estimate.unavailable("no balanced completed-trade volume");
        int participation = "Low".equals(risk) ? 1 : "High".equals(risk) ? 5 : 3;
        long capacity = (balancedVolume / 100L) * participation
            + ((balancedVolume % 100L) * participation) / 100L;
        long quantity = Math.min(plannedQuantity, capacity);
        if (remainingBuyLimitPerHour > 0L) quantity = Math.min(quantity, remainingBuyLimitPerHour);
        if (quantity <= 0L) return Estimate.unavailable("observed volume is too thin at the selected participation level");
        long net = quantity > Long.MAX_VALUE / netGpPerItem ? Long.MAX_VALUE : quantity * netGpPerItem;
        return Estimate.available(net, quantity, balancedVolume, participation);
    }

    public static final class Estimate
    {
        private final boolean available;
        private final long estimatedNetGp, estimatedQuantity, balancedVolume;
        private final int participationPercent;
        private final String reason;
        private Estimate(boolean available,long net,long quantity,long volume,int share,String reason)
        { this.available=available; estimatedNetGp=net; estimatedQuantity=quantity; balancedVolume=volume; participationPercent=share; this.reason=reason; }
        private static Estimate unavailable(String reason) { return new Estimate(false,0L,0L,0L,0,reason); }
        private static Estimate available(long net,long quantity,long volume,int share) { return new Estimate(true,net,quantity,volume,share,""); }
        public boolean isAvailable(){return available;}
        public long getEstimatedNetGp(){return estimatedNetGp;}
        public long getEstimatedQuantity(){return estimatedQuantity;}
        public long getBalancedVolume(){return balancedVolume;}
        public int getParticipationPercent(){return participationPercent;}
        public String getReason(){return reason;}
    }
}
