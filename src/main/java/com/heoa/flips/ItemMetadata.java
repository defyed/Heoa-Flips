package com.heoa.flips;

public final class ItemMetadata
{
    private final int id;
    private final String name;
    private final Integer buyLimit;
    private final boolean members;
    private final Long value;

    public ItemMetadata(int id, String name, Integer buyLimit, boolean members, Long value)
    {
        this.id = id;
        this.name = name;
        this.buyLimit = buyLimit;
        this.members = members;
        this.value = value;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public Integer getBuyLimit() { return buyLimit; }
    public boolean isMembers() { return members; }
    public Long getValue() { return value; }
}
