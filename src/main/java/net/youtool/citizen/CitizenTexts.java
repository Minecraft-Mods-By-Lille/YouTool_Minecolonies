package net.youtool.citizen;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** What the citizen window says, including when something is missing. */
public final class CitizenTexts {
    private CitizenTexts() {
    }

    /** @param jobKey MineColonies' translation key of the job, empty without one */
    public static MutableComponent job(String jobKey, boolean child) {
        if (!jobKey.isEmpty()) {
            return Component.translatableEscape(jobKey);
        }
        return Component.translatable(child ? "youtool.citizen.child" : "youtool.citizen.no_job");
    }

    /**
     * A home or workplace.
     *
     * @param assigned whether the citizen has one
     * @param name     the hut's name, null while the client does not know the hut
     * @param noneKey  what to say without one
     */
    public static MutableComponent place(boolean assigned, String name, String noneKey) {
        if (!assigned) {
            return Component.translatable(noneKey);
        }
        return name == null ? Component.translatable("youtool.citizen.unknown") : Component.translatableEscape(name);
    }

    /** "7.5 / 10", without a needless ".0". */
    public static String amount(double value, double max) {
        return number(value) + " / " + number(max);
    }

    private static String number(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : Double.toString(rounded);
    }
}
