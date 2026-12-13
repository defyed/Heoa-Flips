package com.heoa.flips;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Keybind;
import java.awt.event.KeyEvent;

@ConfigGroup("heoa-flips")
public interface HeoaFlipsConfig extends Config
{
    @ConfigItem(
        keyName = "enableMarketData",
        name = "Enable market data",
        description = "Allow Steezy Flips to request public OSRS market data.",
        warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers"
    )
    default boolean enableMarketData()
    {
        return false;
    }

    @ConfigItem(
        keyName = "strategyTimeframe",
        name = "Default strategy timeframe",
        description = "Saved selection for the Steezy Flips recommendation timeframe."
    )
    default String strategyTimeframe()
    {
        return "2h";
    }

    @ConfigItem(
        keyName = "strategyRisk",
        name = "Default strategy risk",
        description = "Saved Low, Medium, or High recommendation risk setting."
    )
    default String strategyRisk()
    {
        return "Medium";
    }

    @ConfigItem(
        keyName = "enableQuickSet",
        name = "Enable GE quick-entry",
        description = "Allow the configured keybind to fill the selected Steezy Flips quantity or price into the open GE numeric prompt. You must review and confirm every offer."
    )
    default boolean enableQuickSet()
    {
        return false;
    }

    @ConfigItem(
        keyName = "quickSetKeybind",
        name = "GE quick-entry keybind",
        description = "Key to fill the selected recommendation into the open GE price or quantity prompt. Set to Not Set to disable the key."
    )
    default Keybind quickSetKeybind()
    {
        return new Keybind(KeyEvent.VK_E, 0);
    }
}
