package com.heoa.flips;

public final class CapitalPlanner
{
    public enum Risk
    {
        LOW(5L),
        BALANCED(8L),
        AGGRESSIVE(10L);

        private final long bankrollPercentPerSlot;

        Risk(long bankrollPercentPerSlot)
        {
            this.bankrollPercentPerSlot = bankrollPercentPerSlot;
        }
    }

    public static final class Plan
    {
        private final long quantity;
        private final long capitalGp;
        private final long slotBudgetGp;
        private final long reserveGp;

        private Plan(long quantity, long capitalGp, long slotBudgetGp, long reserveGp)
        {
            this.quantity = quantity;
            this.capitalGp = capitalGp;
            this.slotBudgetGp = slotBudgetGp;
            this.reserveGp = reserveGp;
        }

        public long getQuantity() { return quantity; }
        public long getCapitalGp() { return capitalGp; }
        public long getSlotBudgetGp() { return slotBudgetGp; }
        public long getReserveGp() { return reserveGp; }
    }

    private CapitalPlanner()
    {
    }

    public static Plan plan(long bankrollGp, int geSlots, Risk risk, long buyPrice, Integer buyLimit)
    {
        if (bankrollGp <= 0L || geSlots <= 0 || geSlots > 8 || risk == null || buyPrice <= 0L)
        {
            return new Plan(0L, 0L, 0L, Math.max(0L, bankrollGp));
        }

        long usableGp = bankrollGp - bankrollGp / 5L;
        long reserveGp = bankrollGp - usableGp;
        long perSlotCap = (bankrollGp / 100L) * risk.bankrollPercentPerSlot
            + ((bankrollGp % 100L) * risk.bankrollPercentPerSlot) / 100L;
        long equalSlotShare = usableGp / geSlots;
        long slotBudget = Math.min(perSlotCap, equalSlotShare);
        long quantity = slotBudget / buyPrice;
        if (buyLimit != null && buyLimit >= 0)
        {
            quantity = Math.min(quantity, buyLimit.longValue());
        }
        long capital = quantity > 0L && buyPrice > Long.MAX_VALUE / quantity
            ? Long.MAX_VALUE : quantity * buyPrice;
        return new Plan(quantity, capital, slotBudget, reserveGp);
    }
}
