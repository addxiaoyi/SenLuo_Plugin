package net.kaleidoscope.doll;

import net.momirealms.craftengine.bukkit.entity.furniture.element.ItemDisplayFurnitureElementConfig;
import net.momirealms.craftengine.core.entity.furniture.element.FurnitureElement;
import net.momirealms.craftengine.core.entity.player.Player;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

/** Three-stage lottery animation; the stage comes from the saved remaining ticks. */
final class LotteryAnimation implements FurnitureElement {
    static final int INSERT_END = 46;
    static final int SPIN_END = 11;
    private final LotteryController controller;
    private List<FurnitureElement> elements = List.of();

    LotteryAnimation(LotteryController controller) { this.controller = controller; }

    /** Rebuilds the display for the given remaining ticks; zero clears every element. */
    synchronized void render(int ticks, int tier, String token) {
        List<FurnitureElement> next = ticks <= 0 ? List.of() : List.of(create(ticks, tier, token));
        List<FurnitureElement> previous = elements;
        elements = next;
        for (Player viewer : controller.furniture().trackedBy()) {
            for (FurnitureElement element : previous) element.hide(viewer);
            for (FurnitureElement element : next) element.show(viewer);
        }
    }

    synchronized void clear() { render(0, 0, null); }

    private FurnitureElement create(int ticks, int tier, String token) {
        String item;
        float scale;
        float lift = 0;
        float yaw = 0;
        float roll = 0;
        if (ticks >= INSERT_END) {
            // Token sinks into the coin slot while shrinking.
            float progress = (60 - ticks) / 14f;
            item = token;
            scale = 0.4f * (1 - 0.7f * progress);
            lift = 1.1f - 0.4f * progress;
        } else if (ticks >= SPIN_END) {
            // Machine body turns around Y with a light wobble.
            int step = 45 - ticks;
            item = controller.furniture().id().toString();
            scale = 1.001f;
            yaw = step * 12f;
            roll = (float) Math.sin(step * 0.8) * 3f;
        } else {
            // Gift box of the paid tier rises from the outlet.
            float progress = (10 - ticks) / 9f;
            item = GiftBoxes.BOXES.get(tier);
            scale = 0.5f;
            lift = 0.2f + 0.6f * progress;
        }
        var config = ItemDisplayFurnitureElementConfig.FACTORY.create(ConfigSection.of("doll.lottery", Map.of(
                "item", item, "display_transform", "none", "position", "0,0.5,0",
                "scale", vector(scale, scale, scale), "translation", vector(0, lift, 0),
                "rotation", vector(0, yaw, roll))));
        return config.create(controller.furniture());
    }

    private static String vector(float x, float y, float z) {
        return String.format(Locale.ROOT, "%f,%f,%f", x, y, z);
    }

    @Override public synchronized void show(Player player) { for (FurnitureElement e : elements) e.show(player); }
    @Override public synchronized void update(Player player) { for (FurnitureElement e : elements) e.update(player); }
    @Override public synchronized void hide(Player player) { for (FurnitureElement e : elements) e.hide(player); }
    @Override public void gatherInteractableEntityId(IntConsumer ids) { /* The furniture keeps its own interaction hitbox. */ }
}
