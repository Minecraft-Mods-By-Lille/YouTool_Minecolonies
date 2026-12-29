package net.youtool.production;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.GenericRecipe;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.crafting.ModCraftingTypes;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.api.crafting.registry.CraftingType;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.RestaurantMenuModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingAlchemist;
import com.minecolonies.core.colony.crafting.CustomRecipe;
import com.minecolonies.core.colony.crafting.CustomRecipeManager;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.youtool.production.ProductionReport.Outcome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sets a crafting hut up for a restaurant's menu: follows each dish back through its recipes and teaches the hut the
 * ones MineColonies lets it learn. Recipes are only added. The caller checks permissions.
 */
public class ProductionLine {
    /** Steps back from a dish; anything further down counts as a raw material. */
    private static final int MAX_DEPTH = 8;

    private final IBuilding target;
    private final ServerLevel level;
    private final List<AbstractCraftingBuildingModule> modules;
    /** Crafting table and furnace recipes of the game, by what they make. */
    private final Map<Item, List<RecipeHolder<?>>> gameRecipes = new HashMap<>();
    private final Set<Item> visited = new HashSet<>();
    private final Set<Item> path = new HashSet<>();
    private final ProductionReport report = new ProductionReport();

    /** A game recipe filled in with real items, as it would lie in the hut window. */
    private record Plan(RecipeHolder<?> holder, List<ItemStack> grid, ItemStack output) {
        boolean smelting() {
            return holder.value().getType() == RecipeType.SMELTING;
        }
    }

    private ProductionLine(IBuilding target, ServerLevel level) {
        this.target = target;
        this.level = level;
        this.modules = teachable(target);
        index(RecipeType.CRAFTING);
        index(RecipeType.SMELTING);
    }

    /** Whether the hut has a place for crafting table or furnace recipes, even if its level still closes it. */
    public static boolean canBeSetUp(IBuilding hut) {
        return !teachable(hut).isEmpty();
    }

    public static boolean isRestaurant(IBuilding hut) {
        return hut.getModule(BuildingModules.RESTAURANT_MENU) != null;
    }

    public static ProductionReport setUp(IBuilding restaurant, IBuilding target, ServerLevel level) {
        ProductionLine line = new ProductionLine(target, level);
        RestaurantMenuModule menu = restaurant.getModule(BuildingModules.RESTAURANT_MENU);
        List<Item> dishes = menu.getMenu().stream()
                .map(ItemStorage::getItem)
                .sorted(Comparator.comparing(ProductionLine::id))
                .toList();
        if (dishes.isEmpty()) {
            line.report.emptyMenu();
        }
        dishes.forEach(dish -> line.follow(dish, 0));
        if (!line.report.items(Outcome.TAUGHT).isEmpty()) {
            target.markDirty();
        }
        return line.report;
    }

    private static List<AbstractCraftingBuildingModule> teachable(IBuilding hut) {
        // The alchemist's crafting module only holds its built-in potion: it can never be taught.
        return hut.getModules(AbstractCraftingBuildingModule.class).stream()
                .filter(module -> module instanceof AbstractCraftingBuildingModule.Crafting
                        && !(module instanceof BuildingAlchemist.CraftingModule)
                        || module instanceof AbstractCraftingBuildingModule.Smelting)
                .toList();
    }

    private <T extends Recipe<?>> void index(RecipeType<? super T> type) {
        @SuppressWarnings({"unchecked", "rawtypes"})
        List<RecipeHolder<?>> all = (List) level.getRecipeManager().getAllRecipesFor((RecipeType) type);
        for (RecipeHolder<?> holder : all) {
            ItemStack result = holder.value().getResultItem(level.registryAccess());
            if (!holder.value().isSpecial() && !result.isEmpty()) {
                gameRecipes.computeIfAbsent(result.getItem(), key -> new ArrayList<>()).add(holder);
            }
        }
    }

    private void follow(Item item, int depth) {
        if (depth > MAX_DEPTH) {
            report.add(Outcome.RAW, item);
            return;
        }
        if (!visited.add(item)) {
            return;
        }
        path.add(item);

        IRecipeStorage known = hutRecipe(item);
        List<CustomRecipe> builtIn = CustomRecipeManager.getInstance().getRecipeByOutput(item);
        if (known != null) {
            // The hut makes it already: the line goes on with what that recipe uses.
            if (known.getRecipeSource() != null) {
                report.add(Outcome.AUTOMATIC, item);
            }
            follow(known.getCleanedInput(), depth);
        } else if (!builtIn.isEmpty()) {
            followBuiltIn(item, builtIn, depth);
        } else {
            followGameRecipe(item, depth);
        }
        path.remove(item);
    }

    private void follow(List<ItemStorage> inputs, int depth) {
        inputs.forEach(input -> follow(input.getItem(), depth + 1));
    }

    private IRecipeStorage hutRecipe(Item item) {
        for (AbstractCraftingBuildingModule module : target.getModules(AbstractCraftingBuildingModule.class)) {
            for (IToken<?> token : module.getRecipes()) {
                IRecipeStorage recipe = IColonyManager.getInstance().getRecipeManager().getRecipes().get(token);
                if (recipe != null && (recipe.getPrimaryOutput().is(item)
                        || recipe.getAlternateOutputs().stream().anyMatch(other -> other.is(item)))) {
                    return recipe;
                }
            }
        }
        return null;
    }

    /** MineColonies hands these out by itself, so they are never taught: only their ingredients are followed. */
    private void followBuiltIn(Item item, List<CustomRecipe> recipes, int depth) {
        // Best first: what a hut of the colony has now, what one gets later; this hut before the others.
        CustomRecipe recipe = recipes.stream().min(Comparator
                .<CustomRecipe, Outcome>comparing(this::builtInOutcome)
                .thenComparingInt(r -> gets(target, r) ? 0 : 1)
                .thenComparingInt(r -> -stocked(r.getRecipeStorage().getCleanedInput()))
                .thenComparingInt(CustomRecipe::getMinBuildingLevel)
                .thenComparing(r -> r.getRecipeId().toString())).orElseThrow();
        report.add(builtInOutcome(recipe), item);
        follow(recipe.getRecipeStorage().getCleanedInput(), depth);
    }

    /** Whether a hut of the colony has the built-in recipe now, only later, or no hut there can ever get it. */
    private Outcome builtInOutcome(CustomRecipe recipe) {
        Outcome outcome = Outcome.NO_HUT;
        for (IBuilding hut : target.getColony().getServerBuildingManager().getBuildings().values()) {
            if (!gets(hut, recipe)) {
                continue;
            }
            if (hut.getBuildingLevel() > 0 && recipe.isValidForBuilding(hut)) {
                return Outcome.AUTOMATIC;
            }
            if (hut.getBuildingLevel() <= recipe.getMaxBuildingLevel()) {
                outcome = Outcome.NEEDS_LEVEL;
            }
        }
        return outcome;
    }

    private static boolean gets(IBuilding hut, CustomRecipe recipe) {
        return hut.getModules(AbstractCraftingBuildingModule.class).stream()
                .anyMatch(module -> module.getCustomRecipeKey().equals(recipe.getCrafter()));
    }

    private int stocked(List<ItemStorage> inputs) {
        return (int) inputs.stream().filter(input -> inWarehouses(input.getItemStack()) > 0).count();
    }

    private void followGameRecipe(Item item, int depth) {
        List<Plan> plans = gameRecipes.getOrDefault(item, List.of()).stream()
                .map(this::plan)
                .filter(plan -> plan != null)
                .toList();
        if (plans.isEmpty()) {
            report.add(Outcome.RAW, item);
            return;
        }
        // One the hut takes, then one the warehouses can feed, then the simplest one. The same on every click.
        Plan chosen = plans.stream().min(Comparator
                .<Plan>comparingInt(plan -> moduleFor(plan) != null ? 0 : 1)
                .thenComparingInt(plan -> -(int) plan.grid().stream().filter(stack -> inWarehouses(stack) > 0).count())
                .thenComparingInt(plan -> remaining(plan).size())
                .thenComparingInt(plan -> plan.holder().id().getPath().equals(id(item).getPath()) ? 0 : 1)
                .thenComparing(plan -> plan.holder().id())).orElseThrow();

        // Ingredients first, so a hut with few slots learns the line from the bottom up.
        chosen.grid().stream().filter(stack -> !stack.isEmpty()).forEach(stack -> follow(stack.getItem(), depth + 1));
        teach(item, chosen);
    }

    private void teach(Item item, Plan plan) {
        AbstractCraftingBuildingModule module = moduleFor(plan);
        if (module == null) {
            // A module that offers nothing at all is closed for now, like the bakery's below level 3.
            boolean closed = modules.stream().anyMatch(m -> m.getSupportedCraftingTypes().isEmpty());
            report.add(closed ? Outcome.NEEDS_LEVEL : Outcome.NOT_HERE, item);
            return;
        }
        IToken<?> token = IColonyManager.getInstance().getRecipeManager().checkOrAddRecipe(storage(module, plan));
        report.add(module.addRecipe(token) ? Outcome.TAUGHT : Outcome.NO_SLOTS, item);
    }

    /** The hut's module that accepts the recipe, whether or not it has a free slot. MineColonies decides. */
    private AbstractCraftingBuildingModule moduleFor(Plan plan) {
        for (AbstractCraftingBuildingModule module : modules) {
            CraftingType needed = plan.smelting() ? ModCraftingTypes.SMELTING.get() : ModCraftingTypes.SMALL_CRAFTING.get();
            if (!module.canLearn(needed) || !plan.smelting() && !fits(plan, gridSize(module))) {
                continue;
            }
            IRecipeStorage storage = storage(module, plan);
            if (module.isRecipeCompatible(GenericRecipe.builder(storage).build())) {
                return module;
            }
        }
        return null;
    }

    /** As the hut window: a 3x3 grid for a module that can learn large recipes, else 2x2. */
    private static int gridSize(AbstractCraftingBuildingModule module) {
        return module.canLearn(ModCraftingTypes.LARGE_CRAFTING.get()) ? 3 : 2;
    }

    private static boolean fits(Plan plan, int size) {
        return ((CraftingRecipe) plan.holder().value()).canCraftInDimensions(size, size);
    }

    private IRecipeStorage storage(AbstractCraftingBuildingModule module, Plan plan) {
        if (plan.smelting()) {
            return RecipeStorage.builder()
                    .withInputs(List.of(new ItemStorage(plan.grid().get(0).copy())))
                    .withPrimaryOutput(plan.output().copy())
                    .withGridSize(1)
                    .withIntermediate(Blocks.FURNACE)
                    .build();
        }
        int size = gridSize(module);
        return RecipeStorage.builder()
                .withInputs(layOut((CraftingRecipe) plan.holder().value(), plan.grid(), size).stream()
                        .map(stack -> new ItemStorage(stack.copy()))
                        .toList())
                .withPrimaryOutput(plan.output().copy())
                .withSecondaryOutputs(remaining(plan))
                .withGridSize(size)
                .withIntermediate(Blocks.AIR)
                .build();
    }

    /** Puts one item per ingredient into a square grid, keeping the shape of a shaped recipe. */
    private static List<ItemStack> layOut(CraftingRecipe recipe, List<ItemStack> ingredients, int size) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(size * size, ItemStack.EMPTY));
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : size;
        for (int i = 0; i < ingredients.size(); i++) {
            grid.set(i / width * size + i % width, ingredients.get(i));
        }
        return grid;
    }

    /** What stays behind, such as empty buckets and bottles. */
    private static List<ItemStack> remaining(Plan plan) {
        if (plan.smelting()) {
            return List.of();
        }
        CraftingRecipe recipe = (CraftingRecipe) plan.holder().value();
        NonNullList<ItemStack> left = recipe.getRemainingItems(input(recipe, plan.grid()));
        return left.stream().filter(stack -> !stack.isEmpty()).toList();
    }

    private static CraftingInput input(CraftingRecipe recipe, List<ItemStack> ingredients) {
        return CraftingInput.of(3, 3, layOut(recipe, ingredients, 3));
    }

    /** Picks the items for a game recipe. Null if it only leads back to an item it is meant to make. */
    private Plan plan(RecipeHolder<?> holder) {
        Recipe<?> recipe = holder.value();
        Item result = recipe.getResultItem(level.registryAccess()).getItem();
        List<ItemStack> grid = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) {
                grid.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack chosen = choose(ingredient, result);
            if (chosen == null) {
                return null;
            }
            grid.add(chosen);
        }
        if (grid.stream().allMatch(ItemStack::isEmpty)) {
            return null;
        }
        if (recipe instanceof CraftingRecipe crafting) {
            if (!crafting.canCraftInDimensions(3, 3)) {
                return null;
            }
            CraftingInput input = input(crafting, grid);
            if (!crafting.matches(input, level)) {
                return null;
            }
            ItemStack output = crafting.assemble(input, level.registryAccess());
            return output.isEmpty() ? null : new Plan(holder, grid, output);
        }
        net.minecraft.world.item.crafting.AbstractCookingRecipe cooking =
                (net.minecraft.world.item.crafting.AbstractCookingRecipe) recipe;
        return new Plan(holder, grid, cooking.assemble(new SingleRecipeInput(grid.get(0)), level.registryAccess()));
    }

    /**
     * The item to use where several would do: the one the warehouses hold most of, else the first the game lists.
     * Only items the hut allows, unless it allows none of them; then the recipe is followed but not taught.
     */
    private ItemStack choose(Ingredient ingredient, Item result) {
        List<ItemStack> usable = new ArrayList<>();
        for (ItemStack stack : ingredient.getItems()) {
            if (!stack.isEmpty() && !path.contains(stack.getItem()) && !madeFrom(stack.getItem(), result)) {
                usable.add(stack.copyWithCount(1));
            }
        }
        List<ItemStack> allowed = usable.stream().filter(this::allowed).toList();
        ItemStack best = null;
        int most = -1;
        for (ItemStack stack : allowed.isEmpty() ? usable : allowed) {
            int count = inWarehouses(stack);
            if (count > most) {
                best = stack;
                most = count;
            }
        }
        return best;
    }

    private boolean allowed(ItemStack stack) {
        return modules.isEmpty() || modules.stream()
                .anyMatch(module -> module.getIngredientValidator().test(stack).orElse(true));
    }

    /** True for pairs like a block and its items: unpacking a block is not a way to get the item. */
    private boolean madeFrom(Item item, Item result) {
        ItemStack wanted = new ItemStack(result);
        return gameRecipes.getOrDefault(item, List.of()).stream()
                .anyMatch(holder -> holder.value().getIngredients().stream().anyMatch(i -> i.test(wanted)));
    }

    private int inWarehouses(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (IWareHouse warehouse : target.getColony().getServerBuildingManager().getWareHouses()) {
            count += InventoryUtils.getCountFromBuilding(warehouse, new ItemStorage(stack.copyWithCount(1)));
        }
        return count;
    }

    private static net.minecraft.resources.ResourceLocation id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }
}
