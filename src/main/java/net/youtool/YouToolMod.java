package net.youtool;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.youtool.init.ModCreativeTabs;
import net.youtool.init.ModItems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(YouToolMod.MOD_ID)
public class YouToolMod {
    public static final String MOD_ID = "youtool";
    public static final Logger LOGGER = LoggerFactory.getLogger(YouToolMod.class);

    public YouToolMod(IEventBus modEventBus) {
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
    }
}
