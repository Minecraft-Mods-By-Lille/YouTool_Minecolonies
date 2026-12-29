package net.youtool.copy;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** What a copy changed and what it had to leave out. */
public class CopyReport {
    public enum Part {
        SETTINGS, ITEM_LISTS, GUARD_TARGETS, MINIMUM_STOCK, MENU, HIRING_MODE, DELIVERY_PRIORITY, RECIPES
    }

    public enum Reason {
        SLOTS_FULL, LIMIT_REACHED, NOT_POSSIBLE
    }

    private final Map<Part, Integer> copied = new EnumMap<>(Part.class);
    private final Map<Reason, Map<Part, Integer>> missed = new EnumMap<>(Reason.class);
    private boolean partsMissing;

    void copied(Part part, int count) {
        if (count > 0) {
            copied.merge(part, count, Integer::sum);
        }
    }

    void miss(Reason reason, Part part) {
        missed.computeIfAbsent(reason, key -> new EnumMap<>(Part.class)).merge(part, 1, Integer::sum);
    }

    /** The source has something this hut has no place for at all. */
    void partsMissing() {
        partsMissing = true;
    }

    public int copied(Part part) {
        return copied.getOrDefault(part, 0);
    }

    public int missed(Reason reason, Part part) {
        return missed.getOrDefault(reason, Map.of()).getOrDefault(part, 0);
    }

    public List<Component> messages(Component source, Component target) {
        List<Component> lines = new ArrayList<>();
        if (!copied.isEmpty()) {
            lines.add(Component.translatable("youtool.message.copied_from", source, target));
            lines.add(Component.translatable("youtool.report.copied", list(copied)));
        } else if (!missed.isEmpty() || partsMissing) {
            lines.add(Component.translatable("youtool.message.nothing_copied", source, target));
        } else {
            lines.add(Component.translatable("youtool.report.nothing"));
        }
        missed.forEach((reason, parts) -> lines.add(
                Component.translatable("youtool.report." + reason.name().toLowerCase(java.util.Locale.ROOT), list(parts))));
        if (partsMissing) {
            lines.add(Component.translatable("youtool.report.parts_missing"));
        }
        return lines;
    }

    private static Component list(Map<Part, Integer> parts) {
        List<Component> entries = new ArrayList<>();
        parts.forEach((part, count) -> {
            String key = "youtool.part." + part.name().toLowerCase(java.util.Locale.ROOT);
            boolean counted = part != Part.HIRING_MODE && part != Part.DELIVERY_PRIORITY;
            entries.add(counted
                    ? Component.translatable("youtool.report.entry", Component.translatable(key), count)
                    : Component.translatable(key));
        });
        return ComponentUtils.formatList(entries, Component.literal(", "));
    }
}
