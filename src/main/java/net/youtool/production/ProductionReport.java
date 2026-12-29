package net.youtool.production;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;

/** What became of each item of a production line. */
public class ProductionReport {
    public enum Outcome {
        TAUGHT, AUTOMATIC, NEEDS_LEVEL, NO_HUT, NO_SLOTS, NOT_HERE, RAW
    }

    /** More names than this in one line are only counted. */
    private static final int MAX_NAMES = 8;
    private static final int MAX_RAW_NAMES = 20;

    private final Map<Outcome, Set<Item>> items = new EnumMap<>(Outcome.class);
    private boolean emptyMenu;

    void add(Outcome outcome, Item item) {
        items.computeIfAbsent(outcome, key -> new LinkedHashSet<>()).add(item);
    }

    void emptyMenu() {
        emptyMenu = true;
    }

    public boolean isEmptyMenu() {
        return emptyMenu;
    }

    public Set<Item> items(Outcome outcome) {
        return items.getOrDefault(outcome, Set.of());
    }

    public List<Component> messages(Component restaurant, Component target) {
        if (emptyMenu) {
            return List.of(Component.translatable("youtool.line.empty_menu", restaurant));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("youtool.line.title", restaurant, target));
        // Not when the hut turned a recipe away: the lines below say why.
        if (items(Outcome.TAUGHT).isEmpty() && items(Outcome.NEEDS_LEVEL).isEmpty()
                && items(Outcome.NO_SLOTS).isEmpty()) {
            lines.add(Component.translatable("youtool.line.nothing_new"));
        }
        items.forEach((outcome, found) -> lines.add(Component.translatable(
                "youtool.line." + outcome.name().toLowerCase(Locale.ROOT),
                names(found, outcome == Outcome.RAW ? MAX_RAW_NAMES : MAX_NAMES))));
        return lines;
    }

    private static Component names(Set<Item> found, int limit) {
        List<Component> names = found.stream()
                .sorted(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item)))
                .limit(limit)
                .<Component>map(item -> item.getDefaultInstance().getHoverName())
                .toList();
        Component list = ComponentUtils.formatList(names, Component.literal(", "));
        return found.size() > limit
                ? Component.translatable("youtool.line.more", list, found.size() - limit)
                : list;
    }
}
