package com.heoa.flips;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Local development entry point following RuneLite's official example-plugin pattern. */
public final class HeoaFlipsDevLauncher
{
    private HeoaFlipsDevLauncher()
    {
    }

    public static void main(String[] args) throws Exception
    {
        ExternalPluginManager.loadBuiltin(HeoaFlipsPlugin.class);
        RuneLite.main(args);
    }
}
