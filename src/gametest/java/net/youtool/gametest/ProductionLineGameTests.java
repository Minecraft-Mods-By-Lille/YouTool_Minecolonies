package net.youtool.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.tileentities.TileEntityRack;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.youtool.init.ModItems;
import net.youtool.production.ProductionLine;
import net.youtool.production.ProductionReport;
import net.youtool.production.ProductionReport.Outcome;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Setting a hut up for a restaurant's menu. */
@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public class ProductionLineGameTests {
    private static final String TEMPLATE = "igloo/top";
    private static final BlockPos RESTAURANT = new BlockPos(1, 2, 3);
    private static final BlockPos HUT = new BlockPos(5, 2, 3);
    private static final BlockPos OTHER = new BlockPos(3, 2, 5);

    @GameTest(template = TEMPLATE)
    public static void aDishOfSeveralStepsIsTaughtAndASecondClickChangesNothing(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding restaurant = test.restaurant(Items.RABBIT_STEW);
            IBuilding kitchen = test.hut(HUT, ModBlocks.blockHutKitchen, 3);

            ProductionReport report = ProductionLine.setUp(restaurant, kitchen, test.level());

            for (Item taught : List.of(Items.RABBIT_STEW, Items.COOKED_RABBIT, Items.BAKED_POTATO)) {
                helper.assertTrue(report.items(Outcome.TAUGHT).contains(taught), "Not taught: " + taught);
            }
            for (Item raw : List.of(Items.RABBIT, Items.POTATO, Items.CARROT, Items.OAK_LOG)) {
                helper.assertTrue(report.items(Outcome.RAW).contains(raw), "Not raw: " + raw + " in " + report.items(Outcome.RAW));
            }
            helper.assertTrue(report.items(Outcome.NOT_HERE).contains(Items.BOWL), "Bowl: " + report.items(Outcome.NOT_HERE));

            // The shape the hut window saves: the whole 3x3 grid, and a single input for the furnace.
            IRecipeStorage stew = test.recipeFor(kitchen, Items.RABBIT_STEW);
            helper.assertTrue(stew.getGridSize() == 3 && stew.getInput().size() == 9, "Stew shape: " + stew.getInput());
            IRecipeStorage potato = test.recipeFor(kitchen, Items.BAKED_POTATO);
            helper.assertTrue(potato.getGridSize() == 1 && potato.getIntermediate() == Blocks.FURNACE, "Potato shape");

            List<List<IToken<?>>> before = test.recipes(kitchen);
            report = ProductionLine.setUp(restaurant, kitchen, test.level());

            helper.assertTrue(report.items(Outcome.TAUGHT).isEmpty(), "Taught again: " + report.items(Outcome.TAUGHT));
            helper.assertTrue(test.recipes(kitchen).equals(before), "A second click changed the recipes");
            helper.assertTrue(saysNothingNew(report), "A second click has nothing to teach");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void builtInRecipesAreNotTaught(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding restaurant = test.restaurant(Items.BREAD);
            IBuilding bakery = test.hut(HUT, ModBlocks.blockHutBaker, 3);
            IBuilding kitchen = test.hut(OTHER, ModBlocks.blockHutKitchen, 3);

            for (IBuilding hut : List.of(bakery, kitchen)) {
                List<List<IToken<?>>> before = test.recipes(hut);
                ProductionReport report = ProductionLine.setUp(restaurant, hut, test.level());

                helper.assertTrue(report.items(Outcome.TAUGHT).isEmpty(), "Taught: " + report.items(Outcome.TAUGHT));
                helper.assertTrue(report.items(Outcome.AUTOMATIC).contains(Items.BREAD), "Bread not automatic");
                helper.assertTrue(report.items(Outcome.RAW).contains(Items.WHEAT), "Wheat: " + report.items(Outcome.RAW));
                helper.assertTrue(test.recipes(hut).equals(before), "Recipes changed");
            }
        });
    }

    @GameTest(template = TEMPLATE)
    public static void aLowHutSaysSo(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding restaurant = test.restaurant(Items.PUMPKIN_PIE, Items.MUSHROOM_STEW);
            IBuilding bakery = test.hut(HUT, ModBlocks.blockHutBaker, 1);

            ProductionReport report = ProductionLine.setUp(restaurant, bakery, test.level());

            helper.assertTrue(report.items(Outcome.NEEDS_LEVEL).contains(Items.PUMPKIN_PIE), "Built-in pie");
            helper.assertTrue(report.items(Outcome.NEEDS_LEVEL).contains(Items.MUSHROOM_STEW), "Closed teaching");
            helper.assertTrue(report.items(Outcome.TAUGHT).isEmpty(), "Taught: " + report.items(Outcome.TAUGHT));
            helper.assertTrue(!saysNothingNew(report), "The hut turned recipes away");
        });
    }

    /** Built-in recipes arrive only where the colony has their hut, at a high enough level. */
    @GameTest(template = TEMPLATE)
    public static void aBuiltInRecipeNeedsItsHut(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding restaurant = test.restaurant(Items.PUMPKIN_PIE);
            IBuilding kitchen = test.hut(HUT, ModBlocks.blockHutKitchen, 3);

            ProductionReport report = ProductionLine.setUp(restaurant, kitchen, test.level());
            helper.assertTrue(report.items(Outcome.NO_HUT).contains(Items.PUMPKIN_PIE), "No bakery: " + report.items(Outcome.AUTOMATIC));
            helper.assertTrue(!report.items(Outcome.AUTOMATIC).contains(Items.PUMPKIN_PIE), "No bakery, yet automatic");

            IBuilding bakery = test.hut(OTHER, ModBlocks.blockHutBaker, 1);
            report = ProductionLine.setUp(restaurant, kitchen, test.level());
            helper.assertTrue(report.items(Outcome.NEEDS_LEVEL).contains(Items.PUMPKIN_PIE), "Low bakery");

            bakery.setBuildingLevel(3);
            report = ProductionLine.setUp(restaurant, kitchen, test.level());
            helper.assertTrue(report.items(Outcome.AUTOMATIC).contains(Items.PUMPKIN_PIE), "Bakery ready");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void theAlchemistIsNeverSetUp(GameTestHelper helper) {
        inColony(helper, test -> helper.assertTrue(
                !ProductionLine.canBeSetUp(test.hut(HUT, ModBlocks.blockHutAlchemist, 5)), "Alchemist can be set up"));
    }

    @GameTest(template = TEMPLATE)
    public static void existingRecipesStayAsTheyAre(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding restaurant = test.restaurant(Items.RABBIT_STEW);
            IBuilding kitchen = test.hut(HUT, ModBlocks.blockHutKitchen, 3);
            var craft = kitchen.getModule(BuildingModules.CHEF_CRAFT);
            IToken<?> own = dummy(Items.DIRT, Items.RABBIT_STEW);
            craft.addRecipeToList(own, false);
            craft.toggle(craft.getRecipes().indexOf(own));

            ProductionReport report = ProductionLine.setUp(restaurant, kitchen, test.level());

            helper.assertTrue(craft.getRecipes().equals(List.of(own)), "Recipes: " + craft.getRecipes());
            helper.assertTrue(craft.isDisabled(own), "The recipe was switched on");
            helper.assertTrue(report.items(Outcome.RAW).contains(Items.DIRT), "The hut's own recipe was not followed");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void fullSlotsAreReported(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding restaurant = test.restaurant(Items.RABBIT_STEW);
            // Level 1 holds 10 recipes in each module.
            IBuilding kitchen = test.hut(HUT, ModBlocks.blockHutKitchen, 1);
            var craft = kitchen.getModule(BuildingModules.CHEF_CRAFT);
            var smelt = kitchen.getModule(BuildingModules.CHEF_SMELT);
            for (int i = 1; i <= 10; i++) {
                craft.addRecipeToList(dummy(Items.DIRT, Items.COBBLESTONE, i), false);
            }
            List<IToken<?>> before = new ArrayList<>(craft.getRecipes());

            ProductionReport report = ProductionLine.setUp(restaurant, kitchen, test.level());

            helper.assertTrue(report.items(Outcome.NO_SLOTS).contains(Items.RABBIT_STEW), "Full: " + report.items(Outcome.NO_SLOTS));
            helper.assertTrue(craft.getRecipes().equals(before), "Recipes: " + craft.getRecipes());
            helper.assertTrue(smelt.getRecipes().size() == 2, "Furnace recipes: " + smelt.getRecipes().size());

            report = ProductionLine.setUp(restaurant, kitchen, test.level());
            helper.assertTrue(report.items(Outcome.TAUGHT).isEmpty() && !saysNothingNew(report), "Full, yet nothing new");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void leftoversAndStockDecideTheTaughtRecipe(GameTestHelper helper) {
        inColony(helper, test -> {
            var manager = helper.getLevel().getRecipeManager();
            var original = List.copyOf(manager.getRecipes());
            // No vanilla dish leaves a container behind and can be taught, so the test brings its own.
            NonNullList<Ingredient> inputs = NonNullList.of(Ingredient.EMPTY,
                    Ingredient.of(Items.MILK_BUCKET), Ingredient.of(Items.SWEET_BERRIES, Items.GLOW_BERRIES));
            List<RecipeHolder<?>> added = new ArrayList<>(original);
            added.add(new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("youtool", "test_melon"),
                    new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.MELON_SLICE), inputs)));
            manager.replaceRecipes(added);
            try {
                IBuilding restaurant = test.restaurant(Items.MELON_SLICE);
                IBuilding kitchen = test.hut(HUT, ModBlocks.blockHutKitchen, 3);

                ProductionLine.setUp(restaurant, kitchen, test.level());

                IRecipeStorage recipe = test.recipeFor(kitchen, Items.MELON_SLICE);
                helper.assertTrue(recipe.getCraftingToolsAndSecondaryOutputs().stream().anyMatch(s -> s.is(Items.BUCKET)),
                        "No bucket back: " + recipe.getCraftingToolsAndSecondaryOutputs());
                helper.assertTrue(uses(recipe, Items.SWEET_BERRIES), "Nothing in stock: the first one is used");

                test.stock(OTHER, new ItemStack(Items.GLOW_BERRIES, 8));
                IBuilding second = test.hut(HUT.south(2), ModBlocks.blockHutKitchen, 3);
                ProductionLine.setUp(restaurant, second, test.level());

                helper.assertTrue(uses(test.recipeFor(second, Items.MELON_SLICE), Items.GLOW_BERRIES),
                        "The warehouse stock was not used");
            } finally {
                manager.replaceRecipes(original);
            }
        });
    }

    @GameTest(template = TEMPLATE)
    public static void anEmptyMenuIsSaid(GameTestHelper helper) {
        inColony(helper, test -> {
            ProductionReport report = ProductionLine.setUp(test.restaurant(),
                    test.hut(HUT, ModBlocks.blockHutKitchen, 3), test.level());

            helper.assertTrue(report.isEmptyMenu(), "Empty menu not noticed");
            helper.assertTrue(report.messages(net.minecraft.network.chat.Component.empty(),
                    net.minecraft.network.chat.Component.empty()).size() == 1, "More than one line");
        });
    }

    /** Through the tool itself: the restaurant is remembered, the kitchen taught, another restaurant copied to. */
    @GameTest(template = TEMPLATE)
    public static void clickingSetsUpTheHutOnlyWithPermission(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding restaurant = test.restaurant(Items.RABBIT_STEW);
            IBuilding kitchen = test.hut(HUT, ModBlocks.blockHutKitchen, 3);
            IBuilding second = test.hut(OTHER, ModBlocks.blockHutCook, 3);
            ItemStack tool = new ItemStack(ModItems.YOUTOOL.get());
            test.owner.setItemInHand(InteractionHand.MAIN_HAND, tool);
            test.useFirst(test.owner, RESTAURANT, true);

            ServerPlayer stranger = FakePlayerFactory.get(helper.getLevel(),
                    new GameProfile(UUID.fromString("0b7e4a3c-52a1-4a53-9f57-6a2a5b1c9d11"), "Stranger2"));
            stranger.setItemInHand(InteractionHand.MAIN_HAND, tool);
            List<List<IToken<?>>> before = test.recipes(kitchen);
            test.useFirst(stranger, HUT, false);
            helper.assertTrue(test.recipes(kitchen).equals(before), "A stranger taught a hut");
            stranger.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            test.useFirst(test.owner, HUT, false);
            helper.assertTrue(test.recipeFor(kitchen, Items.RABBIT_STEW) != null, "The click taught nothing");

            test.useFirst(test.owner, OTHER, false);
            helper.assertTrue(second.getModule(BuildingModules.RESTAURANT_MENU).getMenu()
                            .equals(restaurant.getModule(BuildingModules.RESTAURANT_MENU).getMenu()),
                    "The menu was not copied to the other restaurant");
            test.owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
    }

    private static boolean saysNothingNew(ProductionReport report) {
        var none = net.minecraft.network.chat.Component.empty();
        return report.messages(none, none).stream().anyMatch(line -> line.getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents text
                && text.getKey().equals("youtool.line.nothing_new"));
    }

    private static boolean uses(IRecipeStorage recipe, Item item) {
        return recipe.getCleanedInput().stream().anyMatch(input -> input.getItem() == item);
    }

    private static IToken<?> dummy(Item input, Item output) {
        return dummy(input, output, 1);
    }

    private static IToken<?> dummy(Item input, Item output, int count) {
        return IColonyManager.getInstance().getRecipeManager().checkOrAddRecipe(RecipeStorage.builder()
                .withInputs(List.of(new ItemStorage(new ItemStack(input))))
                .withPrimaryOutput(new ItemStack(output, count))
                .withGridSize(2)
                .withIntermediate(Blocks.AIR)
                .build());
    }

    private record TestColony(GameTestHelper helper, IColony colony, ServerPlayer owner) {
        ServerLevel level() {
            return helper.getLevel();
        }

        IBuilding hut(BlockPos relative, Block block, int hutLevel) {
            BlockPos pos = helper.absolutePos(relative);
            level().setBlockAndUpdate(pos, block.defaultBlockState());
            colony.getServerBuildingManager()
                    .addNewBuilding((AbstractTileEntityColonyBuilding) level().getBlockEntity(pos), level());
            IBuilding building = IColonyManager.getInstance().getBuilding(level(), pos);
            helper.assertTrue(building != null, "No hut at " + relative);
            building.setBuildingLevel(hutLevel);
            return building;
        }

        IBuilding restaurant(Item... dishes) {
            IBuilding restaurant = hut(RESTAURANT, ModBlocks.blockHutCook, 3);
            for (Item dish : dishes) {
                restaurant.getModule(BuildingModules.RESTAURANT_MENU).addMenuItem(new ItemStack(dish));
                helper.assertTrue(restaurant.getModule(BuildingModules.RESTAURANT_MENU).getMenu()
                        .contains(new ItemStorage(new ItemStack(dish))), "Not on the menu: " + dish);
            }
            return restaurant;
        }

        /** A warehouse with one rack holding the items. */
        void stock(BlockPos relative, ItemStack items) {
            IBuilding warehouse = hut(relative, ModBlocks.blockHutWareHouse, 1);
            helper.assertTrue(warehouse instanceof IWareHouse, "No warehouse");
            BlockPos rack = helper.absolutePos(relative.north());
            level().setBlockAndUpdate(rack, ModBlocks.blockRack.defaultBlockState());
            ((TileEntityRack) level().getBlockEntity(rack)).getInventory().setStackInSlot(0, items);
            warehouse.addContainerPosition(rack);
        }

        List<List<IToken<?>>> recipes(IBuilding hut) {
            return hut.getModules(AbstractCraftingBuildingModule.class).stream()
                    .<List<IToken<?>>>map(module -> List.copyOf(module.getRecipes()))
                    .toList();
        }

        IRecipeStorage recipeFor(IBuilding hut, Item output) {
            return recipes(hut).stream().flatMap(List::stream)
                    .map(token -> IColonyManager.getInstance().getRecipeManager().getRecipes().get(token))
                    .filter(recipe -> recipe.getPrimaryOutput().is(output))
                    .findFirst().orElse(null);
        }

        void useFirst(ServerPlayer player, BlockPos relative, boolean sneaking) {
            BlockPos pos = helper.absolutePos(relative);
            player.setShiftKeyDown(sneaking);
            player.getMainHandItem().onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
            player.setShiftKeyDown(false);
        }
    }

    private static void inColony(GameTestHelper helper, Consumer<TestColony> test) {
        ServerLevel level = helper.getLevel();
        ServerPlayer owner = FakePlayerFactory.getMinecraft(level);
        IColony colony = IColonyManager.getInstance()
                .createColony(level, helper.absolutePos(RESTAURANT), owner, "Test", "Colonial");
        try {
            test.accept(new TestColony(helper, colony, owner));
        } finally {
            IColonyManager.getInstance().deleteColonyByWorld(colony.getID(), false, level);
        }
        helper.succeed();
    }
}
