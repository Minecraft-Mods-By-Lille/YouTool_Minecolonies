package net.youtool.gametest;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.youtool.citizen.CitizenClicks;
import net.youtool.citizen.CitizenTexts;
import net.youtool.init.ModItems;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Citizen info, server side. The window itself only exists on the client. */
@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public class CitizenInfoGameTests {
    private static final String TEMPLATE = "igloo/top";
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    @GameTest(template = TEMPLATE)
    public static void toolTakesTheClickOnACitizenAndChecksPermission(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(POS);
        Listener owner = new Listener(level, "1d1f4f0e-7b0c-4c43-9a55-3d0f4b9a1e01", "CitizenOwner");
        Listener stranger = new Listener(level, "1d1f4f0e-7b0c-4c43-9a55-3d0f4b9a1e02", "CitizenStranger");
        IColony colony = IColonyManager.getInstance().createColony(level, pos, owner, "Test", "Colonial");
        try {
            ICitizenData data = colony.getCitizenManager()
                    .spawnOrCreateCivilian(null, level, new ArrayList<>(List.of(pos)), true);
            EntityCitizen citizen = (EntityCitizen) data.getEntity().orElseThrow();

            var without = click(owner, citizen);
            helper.assertTrue(!without.isCanceled(), "Without the tool the click was taken");

            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOUTOOL.get()));
            var with = click(owner, citizen);
            helper.assertTrue(with.isCanceled() && with.getCancellationResult() == InteractionResult.SUCCESS,
                    "The citizen would still open its window");
            helper.assertTrue(owner.heard.isEmpty(), "Owner was told: " + owner.heard);

            stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOUTOOL.get()));
            helper.assertTrue(click(stranger, citizen).isCanceled(), "Stranger reaches the citizen window");
            helper.assertTrue(stranger.heard.equals(List.of("youtool.citizen.no_permission")),
                    "Stranger was told: " + stranger.heard);

            data.getEntity().ifPresent(entity -> entity.discard());
        } finally {
            IColonyManager.getInstance().deleteColonyByWorld(colony.getID(), false, level);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void visitorsAreLeftAlone(GameTestHelper helper) {
        Listener player = new Listener(helper.getLevel(), "1d1f4f0e-7b0c-4c43-9a55-3d0f4b9a1e03", "CitizenVisitor");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.YOUTOOL.get()));
        for (EntityType<?> type : List.of(ModEntities.VISITOR, EntityType.VILLAGER)) {
            Entity entity = type.create(helper.getLevel());
            helper.assertTrue(!click(player, entity).isCanceled(), "Took the click on " + type);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void missingDataHasPlainTexts(GameTestHelper helper) {
        check(helper, CitizenTexts.job("", false), "youtool.citizen.no_job");
        check(helper, CitizenTexts.job("", true), "youtool.citizen.child");
        check(helper, CitizenTexts.job("com.minecolonies.job.baker", true), "com.minecolonies.job.baker");
        check(helper, CitizenTexts.place(false, null, "youtool.citizen.no_home"), "youtool.citizen.no_home");
        check(helper, CitizenTexts.place(true, null, "youtool.citizen.no_home"), "youtool.citizen.unknown");
        helper.assertTrue(CitizenTexts.amount(20, 20).equals("20 / 20"), CitizenTexts.amount(20, 20));
        helper.assertTrue(CitizenTexts.amount(7.4666, 10).equals("7.5 / 10"), CitizenTexts.amount(7.4666, 10));
        helper.succeed();
    }

    private static void check(GameTestHelper helper, Component text, String key) {
        String found = ((TranslatableContents) text.getContents()).getKey();
        helper.assertTrue(found.equals(key), "Expected " + key + ", got " + found);
    }

    /** The handler is called by itself: MineColonies' own click protection must not be the only thing in the way. */
    private static PlayerInteractEvent.EntityInteract click(FakePlayer player, Entity target) {
        var event = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, target);
        CitizenClicks.onEntityInteract(event);
        return event;
    }

    /** A player that keeps what it is told. */
    private static class Listener extends FakePlayer {
        final List<String> heard = new ArrayList<>();

        Listener(ServerLevel level, String uuid, String name) {
            super(level, new GameProfile(UUID.fromString(uuid), name));
        }

        @Override
        public void displayClientMessage(Component message, boolean overlay) {
            heard.add(((TranslatableContents) message.getContents()).getKey());
        }
    }
}
