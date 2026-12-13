package com.heoa.flips;

/** Estimated liquidation reference for one locally observed holding. */
public final class OwnedItemReview
{
    private final int itemId;
    private final String itemName;
    private final int quantity;
    private final Long sellReferencePrice;
    private final Long estimatedNetValue;
    private final long dataAgeSeconds;

    public OwnedItemReview(int itemId, String itemName, int quantity,
                           Long sellReferencePrice, Long estimatedNetValue,
                           long dataAgeSeconds)
    {
        this.itemId = itemId;
        this.itemName = itemName == null ? "Item " + itemId : itemName;
        this.quantity = quantity;
        this.sellReferencePrice = sellReferencePrice;
        this.estimatedNetValue = estimatedNetValue;
        this.dataAgeSeconds = dataAgeSeconds;
    }

    public int getItemId() { return itemId; }
    public String getItemName() { return itemName; }
    public int getQuantity() { return quantity; }
    public Long getSellReferencePrice() { return sellReferencePrice; }
    public Long getEstimatedNetValue() { return estimatedNetValue; }
    public long getDataAgeSeconds() { return dataAgeSeconds; }
}
