package net.youtool.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.RestaurantMenuModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.youtool.YouToolMod;
import net.youtool.init.ModItems;

/** Run with gradlew.bat runGameTestServer. The namespace is minecraft because the tests use a vanilla template. */
@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public class YouToolGameTests {
    private static final String TEMPLATE = "igloo/top";
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    @GameTest(template = TEMPLATE)
    public static void toolIsRegistered(GameTestHelper helper) {
        helper.assertTrue(BuiltInRegistries.ITEM.getKey(ModItems.YOUTOOL.get()).getNamespace().equals(YouToolMod.MOD_ID),
                "The YouTool item is not registered");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void toolCanBeCrafted(GameTestHelper helper) {
        var recipe = helper.getLevel().getRecipeManager().byKey(ModItems.YOUTOOL.getId());
        helper.assertTrue(recipe.isPresent()
                && recipe.get().value().getResultItem(helper.getLevel().registryAccess()).is(ModItems.YOUTOOL.get()),
                "The YouTool recipe did not load");
        helper.assertTrue(helper.getLevel().getServer().getAdvancements()
                .get(ModItems.YOUTOOL.getId().withPrefix("recipes/tools/")) != null, "The recipe unlock did not load");
        helper.succeed();
    }
    /** Shows how to make a colony with a hut in a test, and how to find the hut from its block. */
    @GameTest(template = TEMPLATE)
    public static void restaurantMenuCanBeRead(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(POS);
        IColony colony = IColonyManager.getInstance()
                .createColony(level, pos, FakePlayerFactory.getMinecraft(level), "Test", "Colonial");
        try {
            level.setBlockAndUpdate(pos, ModBlocks.blockHutCook.defaultBlockState());
            colony.getServerBuildingManager()
                    .addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(pos), level);

            IBuilding building = IColonyManager.getInstance().getBuilding(level, pos);
            helper.assertTrue(building != null, "No hut found at the block");
            building.setBuildingLevel(1);

            RestaurantMenuModule menu = building.getModule(BuildingModules.RESTAURANT_MENU);
            menu.addMenuItem(new ItemStack(Items.BREAD));
            helper.assertTrue(menu.getMenu().contains(new ItemStorage(new ItemStack(Items.BREAD))),
                    "Bread is not on the menu: " + menu.getMenu());
        } finally {
            IColonyManager.getInstance().deleteColonyByWorld(colony.getID(), false, level);
        }
        helper.succeed();
    }
}
