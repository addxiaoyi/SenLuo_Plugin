package net.kaleidoscope.deco;

import net.kaleidoscope.series.InteractiveFurniture;
import net.kaleidoscope.series.InventoryTrade;
import net.kaleidoscope.series.Items;
import net.kaleidoscope.series.ItemState;
import net.kaleidoscope.series.SavedState;
import net.momirealms.craftengine.bukkit.item.BukkitItemManager;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

final class DecoController extends InteractiveFurniture {
    private static final String SAVE_KEY = "kaleidoscope_deco:state_v1";
    private static final String SOFA = "kaleidoscope_deco:kaleidoscope_bar/sofa";
    private static final List<String> MODES = List.of("single", "left", "right", "middle");
    private static final Set<String> COLORS = Set.of("none", "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
            "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");
    private final DecoPlugin deco;
    private String state;
    private String color = "none";
    private String mode = "single";
    private boolean transitioning;

    DecoController(Furniture furniture, DecoPlugin plugin) {
        super(furniture, plugin); deco = plugin; state = furniture.id().asString();
    }
    private boolean sofa() { return state.equals(SOFA); }
    private String variant(String nextState) {
        return nextState.replace(':', '/') + (SOFA.equals(nextState) ? "/style/" + color + "/" + mode : "");
    }

    private DecoRule rule(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        String id = Items.id(held);
        return deco.entry(state).rules().stream().filter(rule -> rule.matches(id, player.isSneaking(), name -> {
            if (!id.startsWith("minecraft:")) return false;
            Tag<Material> tag = Bukkit.getTag(Tag.REGISTRY_ITEMS, NamespacedKey.fromString(name), Material.class);
            return tag != null && tag.isTagged(held.getType());
        })).findFirst().orElse(null);
    }

    private boolean sofaAction(Player player) {
        if (!sofa()) return false;
        String id = Items.id(player.getInventory().getItemInMainHand());
        return id.equals("kaleidoscope_deco:state_tool") || id.equals("minecraft:water_bucket")
                || id.startsWith("minecraft:") && id.endsWith("_dye") && COLORS.contains(id.substring(10, id.length() - 4));
    }

    @Override protected boolean consumesInteraction(Player player) { return transitioning || sofaAction(player) || rule(player) != null; }

    @Override protected void interact(Player player) {
        if (transitioning) return;
        if (sofaAction(player)) { style(player); return; }
        DecoRule rule = rule(player);
        if (rule == null) return;
        if (rule.pending()) { player.sendMessage("这件家具的特殊事件尚未移植，当前状态已保留。"); return; }
        if (rule.dispose() > 0) dispose(player, rule.dispose());
        if (!rule.target().isEmpty() && !transition(player, rule)) return;
        for (String sound : rule.sounds()) location().getWorld().playSound(location(), sound.replace("kaleidoscope:", "kdeco_kaleidoscope:"), SoundCategory.BLOCKS, 1, 1);
        if (rule.eat() != null) eat(player, rule.eat());
        refreshTicker();
    }

    private io.papermc.paper.threadedregions.scheduler.ScheduledTask ticker;
    private int tickCount;
    private static final String BIN_KEY = "kaleidoscope_deco:bin_v1";
    /** Source rubbish bin: newest stack first, list capped at the rule's size. */
    private final java.util.ArrayList<ItemStack> bin = new java.util.ArrayList<>();

    private void dispose(Player player, int limit) {
        var inventory = player.getInventory();
        ItemStack held = inventory.getItemInMainHand();
        if (held.isEmpty()) return;
        bin.add(0, held.clone());
        while (bin.size() > limit) bin.remove(bin.size() - 1);
        inventory.setItemInMainHand(null);
        changed();
    }

    /** Finds the continuous behavior attached to the current state by any rule that enters it. */
    private DecoRule.Tick currentTick() {
        for (DecoPlugin.Entry entry : deco.entries())
            for (DecoRule rule : entry.rules())
                if (rule.tick() != null && rule.target().equals(state)) return rule.tick();
        return null;
    }

    /** Runs the state's tick behavior on the furniture's own region thread, inside the CE read gate. */
    private void refreshTicker() {
        if (ticker != null) { ticker.cancel(); ticker = null; }
        DecoRule.Tick tick = currentTick();
        if (tick == null || !operational()) return;
        tickCount = 0;
        String owner = state;
        ticker = Bukkit.getRegionScheduler().runAtFixedRate(deco, location(), task -> {
            if (!furniture().isValid() || !owner.equals(state) || !operational()) { task.cancel(); return; }
            try (var guard = deco.tryEnterResources()) {
                if (guard == null) return;
                var at = location();
                var world = at.getWorld();
                // Source tick functions run only while a player stands within 20 blocks.
                if (tick.duration() == 0 && world.getNearbyPlayers(at, 20).isEmpty()) return;
                tickCount++;
                if (!tick.particle().isEmpty() && ThreadLocalRandom.current().nextDouble() < tick.chance()) {
                    var particle = org.bukkit.Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(tick.particle()));
                    if (particle != null) world.spawnParticle(particle, at.clone().add(tick.offset().get(0), tick.offset().get(1),
                            tick.offset().get(2)), tick.count(), tick.spread(), tick.spread(), tick.spread(), 0);
                }
                // Source teapot/tick stores the boil timer (0..cycle) into the display's custom_model_data floats[0].
                if (tick.cycle() > 0) cycleModel(tickCount % (tick.cycle() + 1));
                for (DecoRule.Cue cue : tick.cues())
                    if (cue.tick() == tickCount) for (String sound : cue.sounds())
                        world.playSound(at, sound, SoundCategory.BLOCKS, 0.5f, 1);
                if (tick.duration() > 0 && tickCount >= tick.duration() && !tick.finish().isEmpty()) {
                    task.cancel();
                    String next = tick.finish();
                    if (furniture().setVariant(variant(next))) {
                        state = next;
                        furniture().setSourceItem(sourceItem(next));
                        changed();
                    }
                }
            }
        }, 1L, 1L);
    }

    /** Writes the cycle value onto the source item; CE merges source components into the display item. */
    private void cycleModel(int value) {
        var current = furniture().sourceItem();
        ItemStack stack = current == null ? Items.create(furniture().id().asString()) : bukkitStack(current).asQuantity(1);
        var meta = stack.getItemMeta();
        var data = meta.getCustomModelDataComponent();
        data.setFloats(List.of((float) value));
        meta.setCustomModelDataComponent(data);
        stack.setItemMeta(meta);
        furniture().setSourceItem(BukkitItemManager.instance().wrap(stack));
        furniture().refreshElements();
    }

    /** Hands taken basket items to the player on the player's region thread inside the CE read gate. */
    private void give(Player player, List<String> ids) {
        deco.onPlayer(player, () -> {
            try (var guard = deco.tryEnterResources()) {
                if (guard == null || !player.isOnline()) return;
                for (String id : ids) {
                    ItemStack stack = Items.create(id);
                    if (!InventoryTrade.give(player.getInventory(), stack.clone()))
                        player.getWorld().dropItemNaturally(player.getLocation(), stack);
                }
            }
        });
    }

    /** Runs meal sounds and effects on the player's own region thread while holding the CE read gate. */
    private void eat(Player player, DecoRule.Eat eat) {
        deco.onPlayer(player, () -> {
            try (var guard = deco.tryEnterResources()) {
                if (guard == null || !player.isOnline()) return;
                var random = ThreadLocalRandom.current();
                for (DecoRule.Sound sound : eat.sounds()) {
                    if (random.nextDouble() >= sound.chance()) continue;
                    SoundCategory category = switch (sound.category()) {
                        case "ambient" -> SoundCategory.AMBIENT;
                        case "block" -> SoundCategory.BLOCKS;
                        default -> SoundCategory.PLAYERS;
                    };
                    player.getWorld().playSound(player.getLocation(), sound.sound(), category, (float) sound.volume(), 1);
                }
                for (DecoRule.Effect effect : eat.effects()) {
                    if (random.nextDouble() >= effect.chance()) continue;
                    var type = org.bukkit.Registry.EFFECT.get(NamespacedKey.fromString(effect.effect()));
                    if (type == null) throw new IllegalStateException("Unknown meal effect: " + effect.effect());
                    player.addPotionEffect(new org.bukkit.potion.PotionEffect(type, effect.seconds() * 20,
                            effect.amplifier(), false, !effect.hideParticles(), true));
                }
                // Advancements stay parsed in the catalog; granting waits for the user's A/B decision.
            }
        });
    }

    private boolean transition(Player player, DecoRule rule) {
        transitioning = true;
        Item drop = null;
        boolean committed = false;
        try {
            var inventory = player.getInventory();
            int heldSlot = inventory.getHeldItemSlot();
            ItemStack held = inventory.getItemInMainHand().clone();
            String target = rule.target();
            String nextVariant = variant(target);
            if (!furniture().config().variants().containsKey(nextVariant)) {
                throw new IllegalStateException("Missing Deco variant: " + target);
            }
            var source = sourceItem(target);
            ItemStack remaining = null;
            if (rule.consume() && player.getGameMode() != GameMode.CREATIVE) {
                if (held.isEmpty()) return false;
                remaining = held.clone().subtract(1);
            }
            if (!rule.drops().isEmpty()) {
                String id = rule.drops().get(ThreadLocalRandom.current().nextInt(rule.drops().size()));
                ItemStack reward = Items.create(id);
                var at = location();
                // The spawn hook can deny the return. Keep the decorated board in that case.
                drop = at.getWorld().dropItem(at, reward.clone(), item -> item.setPickupDelay(10));
                if (!drop.isValid() || !reward.equals(drop.getItemStack()) || !accessible(player)
                        || inventory.getHeldItemSlot() != heldSlot || !sameItem(held, inventory.getItemInMainHand())) return false;
            }
            if (!furniture().setVariant(nextVariant)) {
                return false;
            }
            state = target;
            furniture().setSourceItem(source);
            changed();
            if (remaining != null) inventory.setItemInMainHand(remaining);
            committed = true;
            if (!rule.gives().isEmpty() && player.getGameMode() != GameMode.CREATIVE) give(player, rule.gives());
            return true;
        } finally {
            if (!committed && drop != null && drop.isValid()) drop.remove();
            transitioning = false;
        }
    }

    private void style(Player player) {
        transitioning = true;
        try {
            styleOnce(player);
        } finally {
            transitioning = false;
        }
    }

    private void styleOnce(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        String id = Items.id(held), nextColor = color, nextMode = mode;
        int cost = 0;
        if (id.equals("kaleidoscope_deco:state_tool")) nextMode = MODES.get((MODES.indexOf(mode) + 1) % MODES.size());
        else if (id.equals("minecraft:water_bucket")) nextColor = "none";
        else { nextColor = id.substring(10, id.length() - 4); cost = player.getGameMode() == GameMode.CREATIVE ? 0 : 1; }
        if (color.equals(nextColor) && mode.equals(nextMode)) return;
        String nextVariant = state.replace(':', '/') + "/style/" + nextColor + "/" + nextMode;
        // Validate the generated visual before taking a dye.
        if (!deco.styles().contains(nextVariant) || !furniture().config().variants().containsKey(nextVariant))
            throw new IllegalStateException("Missing sofa style: " + nextVariant);
        var source = sourceItem(state, nextColor, nextMode);
        String committedColor = nextColor, committedMode = nextMode;
        int heldSlot = player.getInventory().getHeldItemSlot();
        ItemStack expected = held.clone();
        if (!InventoryTrade.exchange(player.getInventory(), held::isSimilar, cost, List.of(), () -> {
            if (!accessible(player) || blocked() || player.getInventory().getHeldItemSlot() != heldSlot
                    || !sameItem(expected, player.getInventory().getItemInMainHand())) return false;
            if (!furniture().setVariant(nextVariant)) return false;
            color = committedColor; mode = committedMode;
            furniture().setSourceItem(source);
            changed();
            return true;
        })) return;
        location().getWorld().playSound(location(), "minecraft:entity.llama.swag", 1, 1);
    }

    private static boolean sameItem(ItemStack expected, ItemStack actual) {
        return actual != null && expected.getAmount() == actual.getAmount() && expected.isSimilar(actual);
    }

    private void saveSource() {
        if (!blocked()) furniture().setSourceItem(sourceItem(state));
    }

    private net.momirealms.craftengine.core.item.Item sourceItem(String nextState) {
        return sourceItem(nextState, color, mode);
    }

    net.momirealms.craftengine.core.item.Item sourceItem(String nextState, String nextColor, String nextMode) {
        CompoundTag saved = new CompoundTag();
        saved.put(SAVE_KEY, savedState(nextState, nextColor, nextMode));
        ItemStack original = furniture().sourceItem() == null ? Items.create(furniture().id().asString())
                : bukkitStack(furniture().sourceItem()).asQuantity(1);
        ItemStack item = ItemState.write(original, deco.stateKey(), saved);
        return BukkitItemManager.instance().wrap(item);
    }

    ItemStack bukkitStack(net.momirealms.craftengine.core.item.Item item) {
        return ItemStackUtils.getBukkitStack(item);
    }

    @Override public void onLoad() { if (!blocked()) { furniture().setVariant(variant(state)); saveSource(); refreshTicker(); } }
    @Override public void onPlace(net.momirealms.craftengine.core.entity.player.Player player) { onLoad(); }
    @Override public void loadCustomDataFromItem(net.momirealms.craftengine.core.item.Item item) {
        ItemStack original = bukkitStack(item);
        CompoundTag root = new CompoundTag(), rejected = new CompoundTag();
        net.kaleidoscope.series.SavedItems.put(rejected, "source_item", original);
        root.put(SAVE_KEY, rejected);
        restoreSafely(root, SAVE_KEY, () -> {
            CompoundTag saved = ItemState.read(original, deco.stateKey());
            if (saved != null) {
                loadCustomData(saved);
                // CE restores held-item data after onLoad/onPlace; refresh the visual and future drop now.
                onLoad();
            }
        });
    }
    @Override public void saveCustomData(CompoundTag root) {
        if (preserveRejected(root)) return;
        root.put(SAVE_KEY, savedState(state));
        CompoundTag stacks = new CompoundTag();
        for (int i = 0; i < bin.size(); i++) net.kaleidoscope.series.SavedItems.put(stacks, String.valueOf(i), bin.get(i));
        root.put(BIN_KEY, stacks);
    }

    private CompoundTag savedState(String nextState) {
        return savedState(nextState, color, mode);
    }

    private CompoundTag savedState(String nextState, String nextColor, String nextMode) {
        CompoundTag saved = new CompoundTag(); saved.putString("state", nextState);
        saved.putString("color", nextColor); saved.putString("mode", nextMode);
        return SavedState.envelope(SavedState.namespace(SAVE_KEY), 1, SavedState.SERIES_SOURCE, saved);
    }
    @Override public void loadCustomData(CompoundTag root) {
        restoreSafely(root, SAVE_KEY, () -> {
            if (!root.containsKey(SAVE_KEY)) return;
            CompoundTag saved = SavedState.payload(root.getCompound(SAVE_KEY), SavedState.namespace(SAVE_KEY),
                    SavedState.SERIES_SOURCE, 1, null);
            if (saved == null) throw new IllegalArgumentException("Invalid Deco save");
            state = SavedState.text(saved, "state"); color = SavedState.text(saved, "color"); mode = SavedState.text(saved, "mode");
            if (!COLORS.contains(color) || !MODES.contains(mode) || !deco.reachable(furniture().id().asString(), state))
                throw new IllegalArgumentException("Unknown or unrelated Deco state");
            bin.clear();
            if (root.containsKey(BIN_KEY)) {
                CompoundTag stacks = root.getCompound(BIN_KEY);
                for (int i = 0; stacks.containsKey(String.valueOf(i)); i++)
                    bin.add(net.kaleidoscope.series.SavedItems.get(stacks, String.valueOf(i), 99));
            }
        });
    }
}
