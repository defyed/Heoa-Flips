package com.heoa.flips;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("heoa-flips")
public interface HeoaFlipsConfig extends Config
{
    @ConfigItem(
        keyName = "enableMarketData",
        name = "Enable market data",
        description = "Allow Heoa-Flips to request public OSRS market data.",
        warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers"
    )
    default boolean enableMarketData()
    {
        return false;
    }
}
