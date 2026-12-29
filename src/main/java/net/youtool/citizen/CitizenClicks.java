package net.youtool.citizen;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.minecolonies.core.network.messages.client.colony.ColonyViewCitizenViewMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.youtool.YouToolMod;
import net.youtool.client.CitizenInfoWindow;
import net.youtool.init.ModItems;

/**
 * Right click on a citizen with the tool. Done here because the citizen reacts before the item is asked.
 * Tavern visitors are another entity and keep their normal behaviour.
 */
@EventBusSubscriber(modid = YouToolMod.MOD_ID)
public class CitizenClicks {
    /** Low: MineColonies' own click protection goes first. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof EntityCitizen citizen)
                || !event.getEntity().getMainHandItem().is(ModItems.YOUTOOL.get())) {
            return;
        }
        // Neither the citizen window nor the inventory.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        if (event.getLevel().isClientSide) {
            // Client class: only ever reached on the client.
            CitizenInfoWindow.show(event.getEntity(), citizen);
        } else if (event.getEntity() instanceof ServerPlayer player) {
            sendData(player, citizen.getCitizenData());
        }
    }

    /** Sends the citizen's newest data with MineColonies' own message, as its own click would have. */
    private static void sendData(ServerPlayer player, ICitizenData citizen) {
        if (citizen == null) {
            player.displayClientMessage(Component.translatable("youtool.citizen.not_ready"), false);
        } else if (!citizen.getColony().getPermissions().hasPermission(player, Action.ACCESS_HUTS)) {
            player.displayClientMessage(Component.translatable("youtool.citizen.no_permission"), false);
        } else {
            new ColonyViewCitizenViewMessage((Colony) citizen.getColony(), citizen).sendToPlayer(player);
        }
    }
}
