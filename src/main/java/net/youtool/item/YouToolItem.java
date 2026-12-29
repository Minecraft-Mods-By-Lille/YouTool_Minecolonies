package net.youtool.item;

import com.minecolonies.api.blocks.AbstractColonyBlock;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.items.component.BuildingId;
import com.minecolonies.api.items.component.ColonyId;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.youtool.copy.CopyReport;
import net.youtool.copy.HutSettingsCopier;
import net.youtool.production.ProductionLine;
import net.youtool.production.ProductionReport;

import java.util.List;

/**
 * The YouTool: handles the clicks on huts and what the tool remembers. The work itself is done elsewhere.
 */
public class YouToolItem extends Item {
    public YouToolItem(Properties properties) {
        super(properties);
    }

    /** Runs before the hut block, so the hut window does not open. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        // Huts are clicked with both hands in turn: only the main hand counts.
        if (context.getHand() != InteractionHand.MAIN_HAND
                || !(level.getBlockState(context.getClickedPos()).getBlock() instanceof AbstractColonyBlock<?>)) {
            return InteractionResult.PASS;
        }

        if (context.getPlayer() instanceof ServerPlayer player) {
            IBuilding hut = IColonyManager.getInstance().getBuilding(level, context.getClickedPos());
            if (hut == null) {
                tell(player, Component.translatable("youtool.message.no_hut"));
            } else if (!mayManage(hut.getColony(), player)) {
                tell(player, Component.translatable("youtool.message.no_permission"));
            } else if (player.isSecondaryUseActive()) {
                remember(stack, hut, player);
            } else {
                apply(stack, hut, player);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void remember(ItemStack stack, IBuilding hut, ServerPlayer player) {
        new ColonyId(hut.getColony().getID(), hut.getColony().getDimension()).writeToItemStack(stack);
        new BuildingId(hut.getPosition()).writeToItemStack(stack);
        tell(player, Component.translatable(ProductionLine.isRestaurant(hut)
                ? "youtool.message.remembered_restaurant" : "youtool.message.remembered", name(hut)));
    }

    private static void apply(ItemStack stack, IBuilding target, ServerPlayer player) {
        ColonyId colonyId = ColonyId.readFromItemStack(stack);
        BuildingId buildingId = BuildingId.readFromItemStack(stack);
        if (!colonyId.hasColonyId() || !buildingId.hasId()) {
            tell(player, Component.translatable("youtool.message.nothing_remembered"));
            return;
        }
        if (colonyId.id() != target.getColony().getID() || !colonyId.dimension().equals(target.getColony().getDimension())) {
            tell(player, Component.translatable("youtool.message.other_colony"));
            return;
        }
        IBuilding source = BuildingId.readBuildingFromItemStack(stack);
        if (source == null) {
            tell(player, Component.translatable("youtool.message.source_gone"));
        } else if (source.getPosition().equals(target.getPosition())) {
            tell(player, Component.translatable("youtool.message.same_hut"));
        } else if (!mayManage(source.getColony(), player)) {
            tell(player, Component.translatable("youtool.message.no_permission"));
        } else if (ProductionLine.isRestaurant(source) && !ProductionLine.isRestaurant(target)
                && ProductionLine.canBeSetUp(target)) {
            ProductionReport report = ProductionLine.setUp(source, target, player.serverLevel());
            report.messages(name(source), name(target)).forEach(line -> tell(player, line));
        } else {
            CopyReport report = HutSettingsCopier.copy(source, target, player);
            report.messages(name(source), name(target)).forEach(line -> tell(player, line));
        }
    }

    private static boolean mayManage(IColony colony, ServerPlayer player) {
        return colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS);
    }

    private static void tell(ServerPlayer player, Component message) {
        player.displayClientMessage(message, false);
    }

    private static Component name(IBuilding hut) {
        // Either the name the player gave the hut, or the translation key of its type.
        return Component.translatableEscape(hut.getBuildingDisplayName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.youtool.youtool.tooltip.remember").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.youtool.youtool.tooltip.copy").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.youtool.youtool.tooltip.citizen").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.youtool.youtool.tooltip.line").withStyle(ChatFormatting.GRAY));

        BuildingId buildingId = BuildingId.readFromItemStack(stack);
        if (!buildingId.hasId()) {
            tooltip.add(Component.translatable("item.youtool.youtool.tooltip.empty").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        // The client only knows the hut's name while it has the colony's data.
        IBuildingView view = BuildingId.readBuildingViewFromItemStack(stack);
        String position = buildingId.id().toShortString();
        tooltip.add((view == null
                ? Component.translatable("item.youtool.youtool.tooltip.hut_at", position)
                : Component.translatable("item.youtool.youtool.tooltip.hut",
                        Component.translatableEscape(view.getBuildingDisplayName()), position))
                .withStyle(ChatFormatting.GOLD));
    }
}
