package net.youtool.init;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.youtool.YouToolMod;

public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YouToolMod.MOD_ID);

    /** The tool itself. A plain item for now: the modes are not built yet. */
    public static final DeferredItem<Item> YOUTOOL =
            ITEMS.registerSimpleItem("youtool", new Item.Properties().stacksTo(1));
}
