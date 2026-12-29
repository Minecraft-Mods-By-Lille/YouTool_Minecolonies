package net.youtool.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.HiringMode;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.api.items.component.BuildingId;
import com.minecolonies.api.research.util.ResearchConstants;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.RestaurantMenuModule;
import com.minecolonies.core.colony.buildings.modules.settings.BoolSetting;
import com.minecolonies.core.colony.buildings.modules.settings.GuardTaskSetting;
import com.minecolonies.core.colony.buildings.modules.settings.IntSetting;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBeekeeper;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingLumberjack;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.colony.crafting.CustomRecipe;
import com.minecolonies.core.colony.crafting.CustomRecipeManager;
import com.minecolonies.core.research.GlobalResearchEffect;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.youtool.copy.CopyReport;
import net.youtool.copy.CopyReport.Part;
import net.youtool.copy.CopyReport.Reason;
import net.youtool.copy.HutSettingsCopier;
import net.youtool.init.ModItems;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Copying hut settings: the copying itself, and the clicks with the tool. */
@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public class CopyHutSettingsGameTests {
    private static final String TEMPLATE = "igloo/top";
    private static final BlockPos FIRST = new BlockPos(1, 2, 3);
    private static final BlockPos SECOND = new BlockPos(5, 2, 3);

    @GameTest(template = TEMPLATE)
    public static void settingsAreOverwrittenAndNotShared(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutMiner, 3);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutMiner, 3);
            IntSetting depth = source.getSetting(BuildingMiner.MAX_DEPTH);
            depth.setValue(7);
            source.getModule(BuildingModules.MINER_WORK).setHiringMode(HiringMode.MANUAL);
            source.alterPickUpPriority(3);

            CopyReport report = HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(target.getSetting(BuildingMiner.MAX_DEPTH).getValue() == 7, "Depth not copied");
            helper.assertTrue(target.getModule(BuildingModules.MINER_WORK).getHiringMode() == HiringMode.MANUAL,
                    "Hiring mode not copied");
            helper.assertTrue(target.getPickUpPriority() == source.getPickUpPriority(), "Delivery priority not copied");
            helper.assertTrue(report.copied(Part.SETTINGS) == 1, "Settings changed: " + report.copied(Part.SETTINGS));
            helper.assertTrue(target.getSetting(BuildingMiner.MAX_DEPTH) != source.getSetting(BuildingMiner.MAX_DEPTH),
                    "The two huts share one value object");
            depth.setValue(20);
            helper.assertTrue(target.getSetting(BuildingMiner.MAX_DEPTH).getValue() == 7, "Target follows the source");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void itemListsAndGuardTargetsAreOverwritten(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutLumberjack, 1);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutLumberjack, 1);
            var saplings = BuildingModules.ITEMLIST_SAPLING;
            source.getModule(saplings).addItem(new ItemStorage(new ItemStack(Items.OAK_SAPLING)));
            target.getModule(saplings).addItem(new ItemStorage(new ItemStack(Items.BIRCH_SAPLING)));
            BoolSetting replant = source.getSetting(BuildingLumberjack.REPLANT);
            replant.copyValue(new BoolSetting(false));

            HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(target.getModule(saplings).getList().equals(source.getModule(saplings).getList()),
                    "Sapling list: " + target.getModule(saplings).getList());
            helper.assertTrue(!target.getSetting(BuildingLumberjack.REPLANT).getValue(), "Replant not copied");

            IBuilding tower = test.hut(FIRST.south(2), ModBlocks.blockHutGuardTower, 1);
            IBuilding other = test.hut(SECOND.south(2), ModBlocks.blockHutGuardTower, 1);
            var targets = BuildingModules.GUARD_ENTITY_LIST;
            var zombie = net.minecraft.resources.ResourceLocation.withDefaultNamespace("zombie");
            var spider = net.minecraft.resources.ResourceLocation.withDefaultNamespace("spider");
            tower.getModule(targets).addEntity(zombie);
            other.getModule(targets).addEntity(spider);

            HutSettingsCopier.copy(tower, other, test.owner);

            helper.assertTrue(other.getModule(targets).getList().equals(List.of(zombie)),
                    "Guard targets: " + other.getModule(targets).getList());
        });
    }

    @GameTest(template = TEMPLATE)
    public static void followIsNotCopied(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutGuardTower, 1);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutGuardTower, 1);
            source.getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.FOLLOW);

            CopyReport report = HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(target.getSetting(AbstractBuildingGuards.GUARD_TASK).getValue().equals(GuardTaskSetting.PATROL),
                    "Guard task: " + target.getSetting(AbstractBuildingGuards.GUARD_TASK).getValue());
            helper.assertTrue(report.missed(Reason.NOT_POSSIBLE, Part.SETTINGS) == 1, "Follow not reported");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void recipesAreOnlyAddedUpToTheSlots(GameTestHelper helper) {
        inColony(helper, test -> {
            // A builder hut holds 2 recipes at level 1 and 4 at level 2.
            var craft = BuildingModules.BUILDER_CRAFT;
            IToken<?> planks = recipe(Items.OAK_LOG, Items.OAK_PLANKS);
            IToken<?> birch = recipe(Items.BIRCH_LOG, Items.BIRCH_PLANKS);
            IToken<?> spruce = recipe(Items.SPRUCE_LOG, Items.SPRUCE_PLANKS);
            IToken<?> jungle = recipe(Items.JUNGLE_LOG, Items.JUNGLE_PLANKS);

            IBuilding source = test.hut(FIRST, ModBlocks.blockHutBuilder, 2);
            var from = source.getModule(craft);
            for (IToken<?> token : List.of(planks, birch, spruce)) {
                helper.assertTrue(from.addRecipe(token), "Source could not learn a recipe");
            }
            from.toggle(from.getRecipes().indexOf(birch));

            IBuilding roomy = test.hut(SECOND, ModBlocks.blockHutBuilder, 2);
            var to = roomy.getModule(craft);
            to.addRecipe(jungle);
            to.addRecipe(planks);
            to.toggle(to.getRecipes().indexOf(planks));

            CopyReport report = HutSettingsCopier.copy(source, roomy, test.owner);

            helper.assertTrue(to.getRecipes().equals(List.of(jungle, planks, birch, spruce)), "Recipes: " + to.getRecipes());
            helper.assertTrue(to.isDisabled(planks), "A recipe the target had was enabled");
            helper.assertTrue(to.isDisabled(birch), "Disabled state of a new recipe not taken over");
            helper.assertTrue(!to.isDisabled(jungle) && !to.isDisabled(spruce), "Wrong recipe disabled");
            helper.assertTrue(report.copied(Part.RECIPES) == 2, "New recipes: " + report.copied(Part.RECIPES));

            IBuilding small = test.hut(FIRST.south(2), ModBlocks.blockHutBuilder, 1);
            var full = small.getModule(craft);
            full.addRecipe(jungle);

            report = HutSettingsCopier.copy(source, small, test.owner);

            helper.assertTrue(full.getRecipes().equals(List.of(jungle, planks)), "Recipes: " + full.getRecipes());
            helper.assertTrue(report.missed(Reason.SLOTS_FULL, Part.RECIPES) == 2,
                    "Recipes reported as not fitting: " + report.missed(Reason.SLOTS_FULL, Part.RECIPES));
        });
    }

    @GameTest(template = TEMPLATE)
    public static void minimumStockAndMenuKeepTheirLimits(GameTestHelper helper) {
        inColony(helper, test -> {
            // Both hold 5 entries per hut level.
            List<net.minecraft.world.item.Item> foods = List.of(Items.BREAD, Items.APPLE, Items.COOKED_BEEF,
                    Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN, Items.COOKED_MUTTON, Items.BAKED_POTATO);
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutCook, 2);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutCook, 1);
            RestaurantMenuModule menu = source.getModule(BuildingModules.RESTAURANT_MENU);
            foods.forEach(food -> menu.addMenuItem(new ItemStack(food)));
            RestaurantMenuModule copy = target.getModule(BuildingModules.RESTAURANT_MENU);
            copy.addMenuItem(new ItemStack(Items.COOKIE));

            CopyReport report = HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(copy.getMenu().size() == 5, "Menu: " + copy.getMenu());
            helper.assertTrue(!copy.getMenu().contains(new ItemStorage(new ItemStack(Items.COOKIE))), "Cookie stayed");
            helper.assertTrue(report.missed(Reason.LIMIT_REACHED, Part.MENU) == 2, "Menu limit not reported");

            IBuilding stocked = test.hut(FIRST.south(2), ModBlocks.blockHutBuilder, 2);
            IBuilding smaller = test.hut(SECOND.south(2), ModBlocks.blockHutBuilder, 1);
            var stock = BuildingModules.MIN_STOCK;
            foods.forEach(food -> stocked.getModule(stock).addMinimumStock(new ItemStack(food), 2));
            smaller.getModule(stock).addMinimumStock(new ItemStack(Items.DIRT), 1);

            report = HutSettingsCopier.copy(stocked, smaller, test.owner);

            helper.assertTrue(!smaller.getModule(stock).isStocked(new ItemStack(Items.DIRT)), "Dirt stayed in stock");
            long kept = foods.stream().filter(food -> smaller.getModule(stock).isStocked(new ItemStack(food))).count();
            helper.assertTrue(kept == 5, "Stock entries: " + kept);
            helper.assertTrue(report.missed(Reason.LIMIT_REACHED, Part.MINIMUM_STOCK) == 2, "Stock limit not reported");
        });
    }

    /** Through the game's own click handling, as a player would do it. */
    @GameTest(template = TEMPLATE)
    public static void clickingCopiesFromTheRememberedHut(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutMiner, 1);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutMiner, 1);
            ((IntSetting) source.getSetting(BuildingMiner.MAX_DEPTH)).setValue(7);
            ItemStack tool = new ItemStack(ModItems.YOUTOOL.get());
            test.owner.setItemInHand(InteractionHand.MAIN_HAND, tool);

            // Nothing remembered: no change.
            test.click(test.owner, FIRST, false);
            helper.assertTrue(!BuildingId.readFromItemStack(tool).hasId(), "A plain click remembered a hut");

            test.click(test.owner, FIRST, true);
            helper.assertTrue(BuildingId.readFromItemStack(tool).id().equals(source.getPosition()), "Hut not remembered");

            test.click(test.owner, SECOND, false);
            helper.assertTrue(target.getSetting(BuildingMiner.MAX_DEPTH).getValue() == 7, "Click did not copy");

            // The remembered hut is gone: no change.
            ((IntSetting) target.getSetting(BuildingMiner.MAX_DEPTH)).setValue(9);
            source.getColony().getServerBuildingManager().removeBuilding(source, java.util.Set.of());
            test.click(test.owner, SECOND, false);
            helper.assertTrue(target.getSetting(BuildingMiner.MAX_DEPTH).getValue() == 9, "Copied from a removed hut");
            test.owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
    }

    @GameTest(template = TEMPLATE)
    public static void nothingChangesWithoutPermission(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutMiner, 1);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutMiner, 1);
            ((IntSetting) source.getSetting(BuildingMiner.MAX_DEPTH)).setValue(7);
            ServerPlayer stranger = FakePlayerFactory.get(helper.getLevel(),
                    new GameProfile(UUID.fromString("0b7e4a3c-52a1-4a53-9f57-6a2a5b1c9d10"), "Stranger"));
            ItemStack own = new ItemStack(ModItems.YOUTOOL.get());
            stranger.setItemInHand(InteractionHand.MAIN_HAND, own);

            // Called on the item itself: MineColonies' own click protection must not be the only thing in the way.
            test.useFirst(stranger, FIRST, true);
            helper.assertTrue(!BuildingId.readFromItemStack(own).hasId(), "A stranger could remember a hut");

            ItemStack tool = new ItemStack(ModItems.YOUTOOL.get());
            test.owner.setItemInHand(InteractionHand.MAIN_HAND, tool);
            test.useFirst(test.owner, FIRST, true);
            stranger.setItemInHand(InteractionHand.MAIN_HAND, tool);
            test.useFirst(stranger, SECOND, false);
            helper.assertTrue(target.getSetting(BuildingMiner.MAX_DEPTH).getValue() == -100,
                    "A stranger changed a hut: " + target.getSetting(BuildingMiner.MAX_DEPTH).getValue());

            stranger.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            test.owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
    }

    @GameTest(template = TEMPLATE)
    public static void beekeeperCollectsBothOnlyWithTheResearch(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutBeekeeper, 1);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutBeekeeper, 1);
            source.getSetting(BuildingBeekeeper.MODE).set(BuildingBeekeeper.BOTH);

            CopyReport report = HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(report.missed(Reason.NOT_POSSIBLE, Part.SETTINGS) == 1, "Copied without the research");

            test.colony.getResearchManager().getResearchEffects()
                    .applyEffect(new GlobalResearchEffect(ResearchConstants.BEEKEEP_2, "", "", 1, 1));
            HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(target.getSetting(BuildingBeekeeper.MODE).getValue().equals(BuildingBeekeeper.BOTH),
                    "Mode: " + target.getSetting(BuildingBeekeeper.MODE).getValue());
        });
    }

    @GameTest(template = TEMPLATE)
    public static void settingsThatNeedAPlaceAreSkippedWithoutIt(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding tower = test.hut(FIRST, ModBlocks.blockHutGuardTower, 1);
            IBuilding other = test.hut(SECOND, ModBlocks.blockHutGuardTower, 1);
            tower.getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.PATROL_MINE);

            CopyReport report = HutSettingsCopier.copy(tower, other, test.owner);

            helper.assertTrue(other.getSetting(AbstractBuildingGuards.GUARD_TASK).getValue().equals(GuardTaskSetting.PATROL),
                    "Mine patrol without a mine");
            helper.assertTrue(report.missed(Reason.NOT_POSSIBLE, Part.SETTINGS) == 1, "Mine patrol not reported");

            IBuilding mine = test.hut(FIRST.south(4), ModBlocks.blockHutMiner, 1);
            ((AbstractBuildingGuards) other).setMinePos(mine.getPosition());
            HutSettingsCopier.copy(tower, other, test.owner);
            helper.assertTrue(other.getSetting(AbstractBuildingGuards.GUARD_TASK).getValue().equals(GuardTaskSetting.PATROL_MINE),
                    "Mine patrol not copied to a tower with a mine");

            var forester = (BuildingLumberjack) test.hut(FIRST.south(2), ModBlocks.blockHutLumberjack, 1);
            var second = (BuildingLumberjack) test.hut(SECOND.south(2), ModBlocks.blockHutLumberjack, 1);
            forester.setRestrictedArea(FIRST, SECOND);

            report = HutSettingsCopier.copy(forester, second, test.owner);

            helper.assertTrue(!second.getSetting(BuildingLumberjack.RESTRICT).getValue(), "Restricted without an area");
            helper.assertTrue(report.missed(Reason.NOT_POSSIBLE, Part.SETTINGS) == 1, "Restriction not reported");

            // With an area of its own the hut takes the setting.
            second.setRestrictedArea(FIRST, SECOND);
            second.getSetting(BuildingLumberjack.RESTRICT).trigger();
            HutSettingsCopier.copy(forester, second, test.owner);

            helper.assertTrue(second.getSetting(BuildingLumberjack.RESTRICT).getValue(), "Restriction not copied");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void improvedBuiltInRecipesAreNotForced(GameTestHelper helper) {
        inColony(helper, test -> {
            var craft = BuildingModules.MECHANIC_CRAFT;
            IBuilding source = test.hut(FIRST, ModBlocks.blockHutMechanic, 3);
            IBuilding target = test.hut(SECOND, ModBlocks.blockHutMechanic, 1);
            var from = source.getModule(craft);
            var to = target.getModule(craft);
            IRecipeStorage builtIn = CustomRecipeManager.getInstance().getRecipes(from.getCustomRecipeKey()).stream()
                    .map(CustomRecipe::getRecipeStorage)
                    .filter(storage -> storage.getPrimaryOutput().is(Items.RAIL))
                    .findFirst().orElseThrow();
            // What a worker's improvement leaves behind: less of one ingredient and no source.
            IToken<?> improved = IColonyManager.getInstance().getRecipeManager().checkOrAddRecipe(RecipeStorage
                    .builder(builtIn)
                    .withInputs(List.of(new ItemStorage(new ItemStack(Items.STICK, 4)),
                            new ItemStorage(new ItemStack(Items.IRON_INGOT, 2))))
                    .withRecipeId(null)
                    .build());
            from.addRecipeToList(improved, false);

            CopyReport report = HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(!to.getRecipes().contains(improved), "An improved built-in recipe was forced on the hut");
            helper.assertTrue(report.missed(Reason.NOT_POSSIBLE, Part.RECIPES) == 1, "Not reported");

            to.addRecipeToList(IColonyManager.getInstance().getRecipeManager().checkOrAddRecipe(builtIn), false);
            report = HutSettingsCopier.copy(source, target, test.owner);

            helper.assertTrue(!to.getRecipes().contains(improved), "A second rails recipe was added");
            helper.assertTrue(report.missed(Reason.NOT_POSSIBLE, Part.RECIPES) == 0, "The hut already has rails");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void theReportSaysWhatWasLeftOut(GameTestHelper helper) {
        inColony(helper, test -> {
            IBuilding university = test.hut(FIRST, ModBlocks.blockHutUniversity, 1);
            IBuilding school = test.hut(SECOND, ModBlocks.blockHutSchool, 1);
            university.getModule(BuildingModules.UNIVERSITY_WORK).setHiringMode(HiringMode.MANUAL);

            CopyReport report = HutSettingsCopier.copy(university, school, test.owner);

            helper.assertTrue(report.missed(Reason.NOT_POSSIBLE, Part.HIRING_MODE) == 1, "Hiring mode not reported");
            List<String> keys = report.messages(Component.empty(), Component.empty()).stream()
                    .map(line -> ((TranslatableContents) line.getContents()).getKey())
                    .toList();
            helper.assertTrue(keys.get(0).equals("youtool.message.nothing_copied")
                    && !keys.contains("youtool.report.nothing"), "Report: " + keys);
        });
    }

    /** A new recipe turning one item into four of another, as the colony knows it. */
    private static IToken<?> recipe(net.minecraft.world.item.Item input, net.minecraft.world.item.Item output) {
        return IColonyManager.getInstance().getRecipeManager().checkOrAddRecipe(RecipeStorage.builder()
                .withInputs(List.of(new ItemStorage(new ItemStack(input))))
                .withPrimaryOutput(new ItemStack(output, 4))
                .withGridSize(2)
                .withIntermediate(Blocks.AIR)
                .build());
    }

    private record TestColony(GameTestHelper helper, IColony colony, ServerPlayer owner) {
        IBuilding hut(BlockPos relative, Block block, int level) {
            ServerLevel world = helper.getLevel();
            BlockPos pos = helper.absolutePos(relative);
            world.setBlockAndUpdate(pos, block.defaultBlockState());
            colony.getServerBuildingManager()
                    .addNewBuilding((AbstractTileEntityColonyBuilding) world.getBlockEntity(pos), world);
            IBuilding building = IColonyManager.getInstance().getBuilding(world, pos);
            helper.assertTrue(building != null, "No hut at " + relative);
            building.setBuildingLevel(level);
            return building;
        }

        private BlockHitResult hit(BlockPos relative) {
            BlockPos pos = helper.absolutePos(relative);
            return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        }

        void click(ServerPlayer player, BlockPos relative, boolean sneaking) {
            player.setShiftKeyDown(sneaking);
            player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                    hit(relative));
            player.setShiftKeyDown(false);
        }

        void useFirst(ServerPlayer player, BlockPos relative, boolean sneaking) {
            player.setShiftKeyDown(sneaking);
            player.getMainHandItem().onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(relative)));
            player.setShiftKeyDown(false);
        }
    }

    private static void inColony(GameTestHelper helper, Consumer<TestColony> test) {
        ServerLevel level = helper.getLevel();
        ServerPlayer owner = FakePlayerFactory.getMinecraft(level);
        IColony colony = IColonyManager.getInstance()
                .createColony(level, helper.absolutePos(FIRST), owner, "Test", "Colonial");
        try {
            test.accept(new TestColony(helper, colony, owner));
        } finally {
            IColonyManager.getInstance().deleteColonyByWorld(colony.getID(), false, level);
        }
        helper.succeed();
    }
}
