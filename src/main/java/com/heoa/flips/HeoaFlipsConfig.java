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

    @ConfigItem(
        keyName = "strategyTimeframe",
        name = "Default AI timeframe",
        description = "Saved selection for the Heoa-Flips recommendation timeframe."
    )
    default String strategyTimeframe()
    {
        return "2h";
    }

    @ConfigItem(
        keyName = "strategyRisk",
        name = "Default AI risk",
        description = "Saved Low, Medium, or High recommendation risk setting."
    )
    default String strategyRisk()
    {
        return "Medium";
    }
}
