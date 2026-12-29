package net.youtool.client;

import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.youtool.YouToolMod;
import net.youtool.citizen.CitizenTexts;

import java.util.Locale;

/** The small window about one citizen, filled from the data the client has of the colony. Client only. */
public class CitizenInfoWindow extends BOWindow {
    private static final ResourceLocation LAYOUT =
            ResourceLocation.fromNamespaceAndPath(YouToolMod.MOD_ID, "gui/citizen.xml");
    private static final String SKILL_NAME_KEY = "com.minecolonies.coremod.gui.citizen.skills.";
    /** MineColonies draws food as ten icons. */
    private static final int FOOD_ICONS = 10;

    private final EntityCitizen citizen;
    private int ticks;

    private CitizenInfoWindow(EntityCitizen citizen) {
        super(LAYOUT);
        this.citizen = citizen;
    }

    public static void show(Player player, EntityCitizen citizen) {
        IColonyView colony = colonyOf(citizen);
        if (colony == null) {
            // Without the colony's data the client cannot check the permission either.
            player.displayClientMessage(Component.translatable("youtool.citizen.not_ready"), false);
        } else if (colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS)) {
            new CitizenInfoWindow(citizen).open();
        }
        // Otherwise the server says why.
    }

    private static IColonyView colonyOf(EntityCitizen citizen) {
        return IColonyManager.getInstance().getColonyView(
                citizen.getCitizenColonyHandler().getColonyId(), citizen.level().dimension());
    }

    @Override
    public void onOpened() {
        super.onOpened();
        fill();
    }

    /** The data can arrive or change while the window is open. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (++ticks % 10 == 0) {
            fill();
        }
    }

    private void fill() {
        IColonyView colony = colonyOf(citizen);
        ICitizenDataView data = colony == null ? null : colony.getCitizen(citizen.getCivilianID());
        set("health", Component.translatable("youtool.citizen.health",
                CitizenTexts.amount(citizen.getHealth(), citizen.getMaxHealth())));
        if (data == null) {
            set("name", citizen.getName());
            set("job", Component.translatable("youtool.citizen.waiting"));
            return;
        }

        set("name", Component.literal(data.getName()));
        set("job", Component.translatable("youtool.citizen.job",
                CitizenTexts.job(data.getJob(), data.isChild())));
        set("home", Component.translatable("youtool.citizen.home",
                place(data.getHomeBuilding(), "youtool.citizen.no_home")));
        set("work", Component.translatable("youtool.citizen.work",
                place(data.getWorkBuilding(), "youtool.citizen.no_work")));
        set("happiness", Component.translatable("youtool.citizen.happiness",
                CitizenTexts.amount(data.getHappiness(), 10)));
        set("food", Component.translatable("youtool.citizen.food", CitizenTexts.amount(
                data.getSaturation() * FOOD_ICONS / ICitizenData.MAX_SATURATION, FOOD_ICONS)));
        set("skills", Component.translatable("youtool.citizen.skills"));
        for (Skill skill : Skill.values()) {
            String id = skill.name().toLowerCase(Locale.ROOT);
            var value = data.getCitizenSkillHandler().getSkills().get(skill);
            set(id, Component.translatable("youtool.citizen.skill",
                    Component.translatableEscape(SKILL_NAME_KEY + id), value == null ? 0 : value.getLevel()));
        }
    }

    private Component place(BlockPos pos, String noneKey) {
        IBuildingView hut = pos == null ? null
                : IColonyManager.getInstance().getBuildingView(citizen.level().dimension(), pos);
        return CitizenTexts.place(pos != null, hut == null ? null : hut.getBuildingDisplayName(), noneKey);
    }

    private void set(String id, Component text) {
        findPaneOfTypeByID(id, Text.class).setText(text);
    }
}
