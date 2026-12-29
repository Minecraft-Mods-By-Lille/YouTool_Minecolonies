package net.youtool.init;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.youtool.YouToolMod;
import net.youtool.item.YouToolItem;

public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YouToolMod.MOD_ID);

    /** The tool itself. */
    public static final DeferredItem<YouToolItem> YOUTOOL =
            ITEMS.registerItem("youtool", YouToolItem::new, new Item.Properties().stacksTo(1));
}
