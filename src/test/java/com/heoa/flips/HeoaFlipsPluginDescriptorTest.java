package com.heoa.flips;

import net.runelite.client.plugins.PluginDescriptor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class HeoaFlipsPluginDescriptorTest
{
    @Test
    public void localTestLauncherCanLoadDeveloperPlugin()
    {
        PluginDescriptor descriptor = HeoaFlipsPlugin.class.getAnnotation(PluginDescriptor.class);
        assertNotNull("Plugin descriptor must be present at runtime", descriptor);
        assertEquals("Steezy Flips", descriptor.name());
        assertTrue("Local RuneLite test launcher requires developerPlugin=true",
            descriptor.developerPlugin());
    }
}
