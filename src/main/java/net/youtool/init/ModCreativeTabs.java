package net.youtool.init;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.youtool.YouToolMod;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, YouToolMod.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> YOUTOOL_TAB =
            CREATIVE_MODE_TABS.register("youtool", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.youtool"))
                    .icon(() -> ModItems.YOUTOOL.get().getDefaultInstance())
                    .displayItems((parameters, output) -> output.accept(ModItems.YOUTOOL.get()))
                    .build());
}
