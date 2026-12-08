package net.kaleidoscope.doll;

import net.kaleidoscope.series.InteractiveFurniture;
import net.kaleidoscope.series.FurnitureTickers;
import net.kaleidoscope.series.InventoryTrade;
import net.kaleidoscope.series.Items;
import net.kaleidoscope.series.SavedState;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.entity.furniture.behavior.FurnitureController;
import net.momirealms.craftengine.core.entity.furniture.tick.FurnitureTicker;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class LotteryController extends InteractiveFurniture {
    private static final String SAVE_KEY = "kaleidoscope_doll:lottery_v1";
    private static final int DRAW_TICKS = 60;
    private final DollPlugin dolls;
    private final List<DrawBag> bags;
    private String pending;
    private int tier;
    private int ticks;
    private boolean outputFailed;
    private boolean delivering;
    private final LotteryAnimation animation = new LotteryAnimation(this);

    public LotteryController(Furniture furniture, DollPlugin plugin) {
        super(furniture, plugin);
        dolls = plugin;
        bags = plugin.catalog().tiers().stream().map(DrawBag::new).toList();
    }

    @Override protected void interact(Player player) {
        try (var guard = plugin.tryEnterResources()) {
            if (guard == null) { player.sendMessage("资源正在重载，请稍后再试。"); return; }
            draw(player);
        }
    }

    // Runs with an admitted resource guard.
    private void draw(Player player) {
        if (pending != null) {
            outputFailed = false;
            player.sendMessage("抽奖正在进行，奖品会从机器掉出。");
            return;
        }
        int selected = dolls.catalog().tokens().indexOf(Items.id(player.getInventory().getItemInMainHand()));
        if (selected < 0) { player.sendMessage("投入铁锭、金锭或钻石，抽取对应档位的玩偶。"); return; }
        DrawBag bag = bags.get(selected);
        String candidate = bag.peek(ThreadLocalRandom.current());
        dolls.gifts().create(selected, candidate);
        String token = dolls.catalog().tokens().get(selected);
        if (!InventoryTrade.exchange(player.getInventory(), s -> Items.id(s).equals(token), 1, List.of(), () -> {
            if (!operational() || !furniture().isValid() || pending != null) return false;
            bag.take(candidate);
            pending = candidate;
            tier = selected;
            ticks = DRAW_TICKS;
            outputFailed = false;
            changed();
            return true;
        })) return;
        location().getWorld().playSound(location(), Sound.BLOCK_LARGE_AMETHYST_BUD_PLACE, 1, 1);
        animate();
    }

    @Override public void gatherElements(java.util.function.Consumer<net.momirealms.craftengine.core.entity.furniture.element.FurnitureElement> elements) {
        elements.accept(animation);
    }

    @Override public void onLoad() {
        if (pending == null) return;
        try (var guard = plugin.tryEnterResources()) {
            if (guard != null) animate();
        }
    }
    @Override public void onPlace(net.momirealms.craftengine.core.entity.player.Player player) { onLoad(); }

    /** Runs on the lottery region thread: display update plus the stage effects. */
    private void animate() {
        animation.render(ticks, tier, dolls.catalog().tokens().get(tier));
        var world = location().getWorld();
        var effect = location().add(0, 1.2, 0);
        if (ticks >= LotteryAnimation.INSERT_END) {
            if (ticks % 4 == 0) {
                world.spawnParticle(org.bukkit.Particle.WAX_ON, effect, 3, 0.15, 0.1, 0.15, 0);
                world.spawnParticle(org.bukkit.Particle.WAX_OFF, effect, 3, 0.15, 0.1, 0.15, 0);
            }
        } else if (ticks >= LotteryAnimation.SPIN_END) {
            if (ticks % 5 == 0) world.playSound(location(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
        } else if (ticks > 0 && ticks % 3 == 0) {
            world.spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, location().add(0, 0.9, 0), 4, 0.25, 0.2, 0.25, 0);
        }
    }

    @Override public <T extends FurnitureController> FurnitureTicker<T> createFurnitureTicker() {
        return FurnitureTickers.current(LotteryController.class, LotteryController::tick);
    }

    private void tick() {
        if (!operational() || !furniture().isValid() || isInteracting() || delivering || pending == null || outputFailed) return;
        // While resources reload, the saved state waits for the next tick.
        try (var guard = plugin.tryEnterResources()) {
            if (guard != null) advance();
        }
    }

    // Runs with an admitted resource guard.
    private void advance() {
        if (ticks > 0) { ticks--; changed(); animate(); return; }
        delivering = true;
        org.bukkit.entity.Item drop = null;
        boolean committed = false;
        try {
            var gift = dolls.gifts().create(tier, pending);
            drop = location().getWorld().dropItemNaturally(location().add(0, 1.8, 0), gift.clone());
            // EntitySpawnEvent cancellation must not consume an already paid prize.
            if (!drop.isValid() || !gift.equals(drop.getItemStack()) || !operational() || !furniture().isValid()) {
                ticks = 20;
                changed();
                return;
            }
            pending = null;
            changed();
            committed = true;
            animation.clear();
            location().getWorld().playSound(location(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 1);
        } catch (RuntimeException exception) {
            outputFailed = true;
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "抽奖机产出失败，奖品已保留：" + location(), exception);
        } finally {
            if (!committed && drop != null && drop.isValid()) drop.remove();
            delivering = false;
        }
    }

    @Override public boolean hasContents() { return pending != null; }

    @Override public void saveCustomData(CompoundTag root) {
        if (preserveRejected(root)) return;
        CompoundTag saved = new CompoundTag();
        saved.putInt("version", 1);
        for (int i = 0; i < bags.size(); i++) saved.putString("tier_" + i, String.join("\n", bags.get(i).snapshot()));
        if (pending != null) {
            saved.putString("pending", pending);
            saved.putInt("tier", tier);
            saved.putInt("ticks", ticks);
        }
        root.put(SAVE_KEY, SavedState.envelope(SavedState.namespace(SAVE_KEY), 1, SavedState.SERIES_SOURCE, saved));
    }

    @Override public void loadCustomData(CompoundTag root) {
        restoreSafely(root, SAVE_KEY, () -> restore(root));
    }

    private void restore(CompoundTag root) {
        if (!root.containsKey(SAVE_KEY)) return;
        CompoundTag saved = SavedState.payload(root.getCompound(SAVE_KEY), SavedState.namespace(SAVE_KEY),
                SavedState.SERIES_SOURCE, 1, null);
        if (SavedState.integer(saved, "version") != 1) throw new IllegalArgumentException("Unsupported lottery save version");
        for (int i = 0; i < bags.size(); i++) {
            String queue = SavedState.text(saved, "tier_" + i);
            bags.get(i).restore(queue == null || queue.isEmpty() ? List.of() : Arrays.asList(queue.split("\n")));
        }
        pending = SavedState.optionalText(saved, "pending");
        if (pending == null) return;
        if (pending.isEmpty()) throw new IllegalArgumentException("Empty pending lottery prize");
        tier = SavedState.integer(saved, "tier");
        ticks = SavedState.integer(saved, "ticks");
        if (tier < 0 || tier >= bags.size() || ticks < 0 || ticks > DRAW_TICKS
                || !dolls.catalog().tiers().get(tier).contains(pending)) throw new IllegalArgumentException("Invalid pending lottery prize");
    }
}
