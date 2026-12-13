package com.heoa.flips;

/** Read-only snapshot of one active user's Grand Exchange offer and its review. */
public final class ActiveOfferReview
{
    private final int slot;
    private final int itemId;
    private final String itemName;
    private final OfferAdvisor.Side side;
    private final long offerPrice;
    private final int totalQuantity;
    private final int filledQuantity;
    private final long ageSeconds;
    private final State state;
    private final OfferAdvisor.Advice advice;

    public ActiveOfferReview(int slot, int itemId, String itemName, OfferAdvisor.Side side,
                             long offerPrice, int totalQuantity, int filledQuantity,
                             OfferAdvisor.Advice advice)
    {
        this(slot, itemId, itemName, side, offerPrice, totalQuantity, filledQuantity, 0L, State.ACTIVE, advice);
    }

    public ActiveOfferReview(int slot, int itemId, String itemName, OfferAdvisor.Side side,
                             long offerPrice, int totalQuantity, int filledQuantity,
                             long ageSeconds, OfferAdvisor.Advice advice)
    {
        this(slot, itemId, itemName, side, offerPrice, totalQuantity, filledQuantity,
            ageSeconds, State.ACTIVE, advice);
    }

    public ActiveOfferReview(int slot, int itemId, String itemName, OfferAdvisor.Side side,
                             long offerPrice, int totalQuantity, int filledQuantity,
                             long ageSeconds, State state, OfferAdvisor.Advice advice)
    {
        this.slot = slot;
        this.itemId = itemId;
        this.itemName = itemName == null ? "Item " + itemId : itemName;
        this.side = side;
        this.offerPrice = offerPrice;
        this.totalQuantity = totalQuantity;
        this.filledQuantity = filledQuantity;
        this.ageSeconds = Math.max(0L, ageSeconds);
        this.state = state == null ? State.ACTIVE : state;
        this.advice = advice;
    }

    public enum State { ACTIVE, COMPLETED, CANCELLED }

    public int getSlot() { return slot; }
    public int getItemId() { return itemId; }
    public String getItemName() { return itemName; }
    public OfferAdvisor.Side getSide() { return side; }
    public long getOfferPrice() { return offerPrice; }
    public int getTotalQuantity() { return totalQuantity; }
    public int getFilledQuantity() { return filledQuantity; }
    public long getAgeSeconds() { return ageSeconds; }
    public State getState() { return state; }
    public OfferAdvisor.Advice getAdvice() { return advice; }
}
