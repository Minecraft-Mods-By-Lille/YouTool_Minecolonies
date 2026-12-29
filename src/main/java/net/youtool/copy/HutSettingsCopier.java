package net.youtool.copy;

import com.minecolonies.api.colony.buildings.HiringMode;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.modules.settings.ISetting;
import com.minecolonies.api.colony.buildings.modules.settings.ISettingKey;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.GenericRecipe;
import com.minecolonies.api.crafting.IGenericRecipe;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.research.util.ResearchConstants;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.AbstractAssignedCitizenModule;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.EntityListModule;
import com.minecolonies.core.colony.buildings.modules.ItemListModule;
import com.minecolonies.core.colony.buildings.modules.MinimumStockModule;
import com.minecolonies.core.colony.buildings.modules.RestaurantMenuModule;
import com.minecolonies.core.colony.buildings.modules.SettingsModule;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.colony.buildings.modules.settings.BeekeeperCollectionSetting;
import com.minecolonies.core.colony.buildings.modules.settings.BoolSetting;
import com.minecolonies.core.colony.buildings.modules.settings.GuardTaskSetting;
import com.minecolonies.core.colony.buildings.modules.settings.RecipeSetting;
import com.minecolonies.core.colony.buildings.modules.settings.SettingKey;
import com.minecolonies.core.colony.buildings.modules.settings.StringSetting;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBeekeeper;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingLumberjack;
import com.minecolonies.core.colony.buildings.workerbuildings.Stash;
import com.minecolonies.core.colony.crafting.CustomRecipeManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.youtool.copy.CopyReport.Part;
import net.youtool.copy.CopyReport.Reason;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Gives one hut the settings of another. Modules are matched by their producer key, so huts of different types share
 * what they have in common. Settings and lists are overwritten, recipes are only added. The caller checks permissions.
 */
public class HutSettingsCopier {
    private final IBuilding target;
    private final ServerPlayer player;
    private final HolderLookup.Provider registries;
    private final CopyReport report = new CopyReport();

    private HutSettingsCopier(IBuilding target, ServerPlayer player) {
        this.target = target;
        this.player = player;
        this.registries = player.registryAccess();
    }

    public static CopyReport copy(IBuilding source, IBuilding target, ServerPlayer player) {
        return new HutSettingsCopier(target, player).run(source);
    }

    private CopyReport run(IBuilding source) {
        // Recipes first: a setting can point at one of them.
        for (IBuildingModule module : source.getModules()) {
            if (module instanceof AbstractCraftingBuildingModule from) {
                if (match(module) instanceof AbstractCraftingBuildingModule to) {
                    addRecipes(from, to);
                } else if (from.getRecipes().stream().anyMatch(token -> !isBuiltIn(from, token))) {
                    report.partsMissing();
                }
            }
        }
        for (IBuildingModule module : source.getModules()) {
            IBuildingModule match = match(module);
            if (module instanceof SettingsModule from) {
                if (match instanceof SettingsModule to) {
                    copySettings(from, to);
                } else {
                    report.partsMissing();
                }
            } else if (module instanceof ItemListModule from) {
                if (match instanceof ItemListModule to) {
                    copyItemList(from, to);
                } else if (!from.getList().isEmpty()) {
                    report.partsMissing();
                }
            } else if (module instanceof EntityListModule from) {
                if (match instanceof EntityListModule to) {
                    copyEntityList(from, to);
                } else if (!from.getList().isEmpty()) {
                    report.partsMissing();
                }
            } else if (module instanceof MinimumStockModule from) {
                if (match instanceof MinimumStockModule to) {
                    copyMinimumStock(from, to);
                } else if (!minimumStock(from).isEmpty()) {
                    report.partsMissing();
                }
            } else if (module instanceof RestaurantMenuModule from) {
                if (match instanceof RestaurantMenuModule to) {
                    copyMenu(from, to);
                } else if (!from.getMenu().isEmpty()) {
                    report.partsMissing();
                }
            } else if (module instanceof AbstractAssignedCitizenModule from) {
                if (!(match instanceof AbstractAssignedCitizenModule to)) {
                    if (from.getHiringMode() != HiringMode.DEFAULT) {
                        report.miss(Reason.NOT_POSSIBLE, Part.HIRING_MODE);
                    }
                } else if (from.getHiringMode() != to.getHiringMode()) {
                    to.setHiringMode(from.getHiringMode());
                    report.copied(Part.HIRING_MODE, 1);
                }
            }
        }
        copyPriority(source);
        target.markDirty();
        return report;
    }

    private IBuildingModule match(IBuildingModule module) {
        String key = module.getProducer().key;
        for (IBuildingModule other : target.getModules()) {
            if (other.getProducer().key.equals(key)) {
                return other;
            }
        }
        return null;
    }

    /**
     * A recipe MineColonies gave the hut by itself. A worker who improves one saves it without a source, so it is also
     * recognised the way MineColonies does it: same result made from the same items, whatever the amounts.
     */
    private static boolean isBuiltIn(AbstractCraftingBuildingModule module, IToken<?> token) {
        IRecipeStorage storage = recipe(token);
        return storage == null || storage.getRecipeSource() != null
                || CustomRecipeManager.getInstance().getRecipes(module.getCustomRecipeKey()).stream()
                .anyMatch(custom -> sameRecipe(custom.getRecipeStorage(), storage));
    }

    private static IRecipeStorage recipe(IToken<?> token) {
        return IColonyManager.getInstance().getRecipeManager().getRecipes().get(token);
    }

    private static boolean sameRecipe(IRecipeStorage first, IRecipeStorage second) {
        return first != null && second != null
                && ItemStack.matches(first.getPrimaryOutput(), second.getPrimaryOutput())
                && ingredients(first).equals(ingredients(second));
    }

    private static Map<Item, Long> ingredients(IRecipeStorage recipe) {
        return recipe.getCleanedInput().stream()
                .collect(Collectors.groupingBy(ItemStorage::getItem, Collectors.counting()));
    }

    private void addRecipes(AbstractCraftingBuildingModule from, AbstractCraftingBuildingModule to) {
        for (IToken<?> token : new ArrayList<>(from.getRecipes())) {
            if (to.getRecipes().contains(token)) {
                continue; // what the target already has stays exactly as it is
            }
            // Recipes MineColonies gives a hut by itself are not forced on another one: they depend on level and research.
            if (isBuiltIn(from, token)) {
                // Nothing is missing if the target has its own version of it.
                if (to.getRecipes().stream().noneMatch(other -> sameRecipe(recipe(other), recipe(token)))) {
                    report.miss(Reason.NOT_POSSIBLE, Part.RECIPES);
                }
            } else if (to.addRecipe(token)) {
                report.copied(Part.RECIPES, 1);
                if (from.isDisabled(token)) {
                    to.toggle(to.getRecipes().indexOf(token));
                    to.switchOrder(0, 0, false); // toggle alone does not send the recipes to the client
                }
            } else {
                IGenericRecipe recipe = GenericRecipe.of(token);
                boolean fits = recipe != null && to.isRecipeCompatible(recipe);
                report.miss(fits ? Reason.SLOTS_FULL : Reason.NOT_POSSIBLE, Part.RECIPES);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void copySettings(SettingsModule from, SettingsModule to) {
        CompoundTag saved = new CompoundTag();
        from.serializeNBT(registries, saved);
        ListTag entries = saved.getList("settingslist", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            ISetting wanted = StandardFactoryController.getInstance().deserializeTag(registries, entry.getCompound("value"));
            ISettingKey key = new SettingKey<>(wanted.getClass(), ResourceLocation.parse(entry.getString("key")));
            ISetting current = to.getSetting(key);
            if (current == null) {
                report.miss(Reason.NOT_POSSIBLE, Part.SETTINGS);
                continue;
            }
            // A new object every time: handing over the source's object would link the two huts.
            CompoundTag before = StandardFactoryController.getInstance().serializeTag(registries, current);
            ISetting value = StandardFactoryController.getInstance().deserializeTag(registries, before.copy());

            if (wanted instanceof RecipeSetting recipeSetting) {
                IToken<?> token = recipeSetting.getValue();
                if (token == null) {
                    continue;
                }
                if (target.getModules(AbstractCraftingBuildingModule.class).stream().noneMatch(m -> m.getRecipes().contains(token))) {
                    report.miss(Reason.NOT_POSSIBLE, Part.SETTINGS);
                    continue;
                }
            } else if (wanted instanceof StringSetting text) {
                if (!takes((StringSetting) value, text.getValue())) {
                    if (!text.getValue().equals(((StringSetting) current).getValue())) {
                        report.miss(Reason.NOT_POSSIBLE, Part.SETTINGS);
                    }
                    continue;
                }
            } else if (BuildingLumberjack.RESTRICT.equals(key) && ((BoolSetting) wanted).getValue()
                    && !hasRestrictedArea()) {
                // The area is not copied, and without one MineColonies switches the setting off again.
                if (!((BoolSetting) current).getValue()) {
                    report.miss(Reason.NOT_POSSIBLE, Part.SETTINGS);
                }
                continue;
            }

            value.copyValue(wanted);
            if (!before.equals(StandardFactoryController.getInstance().serializeTag(registries, value))) {
                to.updateSetting(key, value, player);
                report.copied(Part.SETTINGS, 1);
            }
        }
    }

    /** Whether the target's setting can be put to this option. */
    private boolean takes(StringSetting setting, String option) {
        int index = setting.getSettings().indexOf(option);
        if (index < 0) {
            return false;
        }
        if (setting instanceof BeekeeperCollectionSetting) {
            // Its own check only knows about the research on the client, after the hut window was open.
            return !option.equals(BuildingBeekeeper.BOTH) || target.getColony().getResearchManager()
                    .getResearchEffects().getEffectStrength(ResearchConstants.BEEKEEP_2) > 0;
        }
        if (setting instanceof GuardTaskSetting) {
            // Follow would make the guards follow the player who holds the tool. Mine patrol needs an assigned mine.
            if (option.equals(GuardTaskSetting.FOLLOW) || option.equals(GuardTaskSetting.PATROL_MINE)
                    && target instanceof AbstractBuildingGuards guards && guards.getMinePos() == null) {
                return false;
            }
        }
        return setting.isIndexAllowed(index);
    }

    private boolean hasRestrictedArea() {
        return target instanceof BuildingLumberjack lumberjack
                && lumberjack.getStartRestriction() != null && lumberjack.getEndRestriction() != null;
    }

    private void copyItemList(ItemListModule from, ItemListModule to) {
        if (from.getList().equals(to.getList())) {
            return;
        }
        List<ItemStorage> items = from.getList();
        to.clearItems();
        items.forEach(item -> to.addItem(new ItemStorage(item.getItemStack().copy())));
        report.copied(Part.ITEM_LISTS, 1);
    }

    private void copyEntityList(EntityListModule from, EntityListModule to) {
        int changes = 0;
        for (ResourceLocation entity : to.getList()) {
            if (!from.isEntityInList(entity)) {
                to.removeEntity(entity);
                changes++;
            }
        }
        for (ResourceLocation entity : from.getList()) {
            if (!to.isEntityInList(entity)) {
                to.addEntity(entity);
                changes++;
            }
        }
        report.copied(Part.GUARD_TARGETS, changes);
    }

    /** The module has no getter, so this reads what it would save. */
    private Map<ItemStorage, Integer> minimumStock(MinimumStockModule module) {
        CompoundTag saved = new CompoundTag();
        module.serializeNBT(registries, saved);
        ListTag entries = saved.getList(MinimumStockModule.TAG_MINIMUM_STOCK, Tag.TAG_COMPOUND);
        Map<ItemStorage, Integer> stock = new LinkedHashMap<>();
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            stock.put(new ItemStorage(ItemStack.parseOptional(registries, entry.getCompound(NbtTagConstants.STACK))),
                    entry.getInt(NbtTagConstants.TAG_QUANTITY));
        }
        return stock;
    }

    private void copyMinimumStock(MinimumStockModule from, MinimumStockModule to) {
        Map<ItemStorage, Integer> wanted = minimumStock(from);
        int changes = 0;
        // Removals first, they make room. Only differences are touched.
        for (ItemStorage item : minimumStock(to).keySet()) {
            if (!wanted.containsKey(item)) {
                to.removeMinimumStock(item.getItemStack().copy());
                changes++;
            }
        }
        Map<ItemStorage, Integer> present = minimumStock(to);
        for (Map.Entry<ItemStorage, Integer> entry : wanted.entrySet()) {
            if (entry.getValue().equals(present.get(entry.getKey()))) {
                continue;
            }
            to.addMinimumStock(entry.getKey().getItemStack().copy(), entry.getValue());
            if (entry.getValue().equals(minimumStock(to).get(entry.getKey()))) {
                changes++;
            } else {
                report.miss(Reason.LIMIT_REACHED, Part.MINIMUM_STOCK);
            }
        }
        report.copied(Part.MINIMUM_STOCK, changes);
    }

    private void copyMenu(RestaurantMenuModule from, RestaurantMenuModule to) {
        int changes = 0;
        for (ItemStorage dish : new ArrayList<>(to.getMenu())) {
            if (!from.getMenu().contains(dish)) {
                to.removeMenuItem(dish.getItemStack().copy());
                changes++;
            }
        }
        for (ItemStorage dish : new ArrayList<>(from.getMenu())) {
            if (to.getMenu().contains(dish)) {
                continue;
            }
            to.addMenuItem(dish.getItemStack().copy());
            if (to.getMenu().contains(dish)) {
                changes++;
            } else {
                report.miss(Reason.LIMIT_REACHED, Part.MENU);
            }
        }
        report.copied(Part.MENU, changes);
    }

    /** As in the hut window, only worker huts and the stash have a delivery priority to set. */
    private void copyPriority(IBuilding source) {
        if (!hasPriority(source) || source.getPickUpPriority() == target.getPickUpPriority()) {
            return;
        }
        if (hasPriority(target)) {
            target.alterPickUpPriority(source.getPickUpPriority() - target.getPickUpPriority());
            report.copied(Part.DELIVERY_PRIORITY, 1);
        } else {
            report.miss(Reason.NOT_POSSIBLE, Part.DELIVERY_PRIORITY);
        }
    }

    private static boolean hasPriority(IBuilding building) {
        return building.hasModule(WorkerBuildingModule.class) || building instanceof Stash;
    }
}
