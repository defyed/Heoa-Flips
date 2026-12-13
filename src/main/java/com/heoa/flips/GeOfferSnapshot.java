package com.heoa.flips;

/** Immutable, minimal snapshot of a RuneLite Grand Exchange offer. */
public final class GeOfferSnapshot
{
    private final int itemId;
    private final long price;
    private final int totalQuantity;
    private final int filledQuantity;
    private final long totalGp;
    private final String state;

    public GeOfferSnapshot(int itemId, long price, int totalQuantity, int filledQuantity, long totalGp, String state)
    {
        this.itemId = itemId;
        this.price = price;
        this.totalQuantity = totalQuantity;
        this.filledQuantity = filledQuantity;
        this.totalGp = totalGp;
        this.state = state == null ? "UNKNOWN" : state;
    }

    public int getItemId() { return itemId; }
    public long getPrice() { return price; }
    public int getTotalQuantity() { return totalQuantity; }
    public int getFilledQuantity() { return filledQuantity; }
    public long getTotalGp() { return totalGp; }
    public String getState() { return state; }

    public boolean isEmpty() { return "EMPTY".equals(state); }
    public boolean isBuy()
    {
        return "BUYING".equals(state) || "BOUGHT".equals(state) || "CANCELLED_BUY".equals(state);
    }
    public boolean isSell()
    {
        return "SELLING".equals(state) || "SOLD".equals(state) || "CANCELLED_SELL".equals(state);
    }
}
