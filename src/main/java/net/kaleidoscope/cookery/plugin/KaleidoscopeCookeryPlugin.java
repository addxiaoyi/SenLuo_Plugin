package net.kaleidoscope.cookery.plugin;

import net.kaleidoscope.cookery.block.listener.SteamerFallingBlockListener;
import net.kaleidoscope.cookery.block.listener.SteamerTransientBlockListener;
import net.kaleidoscope.cookery.block.listener.CustomBlockPlaceProtectionListener;
import net.kaleidoscope.cookery.block.listener.DisplayTrackingListener;
import net.kaleidoscope.cookery.block.listener.MillstoneAnimalListener;
import net.kaleidoscope.cookery.block.listener.MillstoneDamageListener;
import net.kaleidoscope.cookery.block.listener.MillstonePlaceListener;
import net.kaleidoscope.cookery.block.listener.TrashCanLandListener;
import net.kaleidoscope.cookery.block.listener.TrashCanListener;
import net.kaleidoscope.cookery.block.listener.ScarecrowTrampleListener;
import net.kaleidoscope.cookery.block.listener.PaddyTillListener;
import net.kaleidoscope.cookery.block.listener.TrashCanRespawnListener;
import net.kaleidoscope.cookery.block.behavior.SteamerBehavior;
import net.kaleidoscope.cookery.block.entity.FruitBasketController;
import net.kaleidoscope.cookery.block.entity.MillstoneController;
import net.kaleidoscope.cookery.block.entity.ScarecrowController;
import net.kaleidoscope.cookery.block.entity.TrashCanController;
import net.kaleidoscope.cookery.block.entity.render.ItemDisplaySet;
import net.kaleidoscope.cookery.entity.cat.FruitBasketCatGoal;
import net.kaleidoscope.cookery.entity.cat.FruitBasketCatListener;
import net.kaleidoscope.cookery.item.listener.CaterpillarListener;
import net.kaleidoscope.cookery.item.listener.BaoziThrowListener;
import net.kaleidoscope.cookery.item.listener.DishCarrierListener;
import net.kaleidoscope.cookery.item.listener.LunchBagListener;
import net.kaleidoscope.cookery.api.BlockTags;
import net.kaleidoscope.cookery.api.ItemTags;
import net.kaleidoscope.cookery.api.MillstoneAnimals;
import net.kaleidoscope.cookery.command.RecipeCommand;
import net.kaleidoscope.cookery.recipe.DishCarriers;
import net.kaleidoscope.cookery.recipe.FoodGroups;
import net.kaleidoscope.cookery.recipe.FoodRecipeManager;
import net.kaleidoscope.cookery.ui.RecipeMenuConfig;
import net.kaleidoscope.cookery.ui.input.AnvilTextPrompt;
import net.kaleidoscope.cookery.item.ItemIcons;
import net.kaleidoscope.cookery.util.BlockEntityNbt;
import net.kaleidoscope.cookery.util.ConsoleMessages;
import net.kaleidoscope.cookery.util.FoliaUtil;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.util.UUIDUtils;

import java.util.UUID;
import net.kaleidoscope.cookery.util.PlacementGuard;
import net.kaleidoscope.cookery.util.UniverseSpigotUtil;
import net.momirealms.antigrieflib.AntiGriefLib;
import org.bstats.bukkit.Metrics;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import net.kaleidoscope.cookery.advancement.AdvancementTracker;
import net.kaleidoscope.cookery.advancement.AdvancementPlacementListener;
import net.kaleidoscope.cookery.advancement.AdvancementGameplayListener;

public final class KaleidoscopeCookeryPlugin extends JavaPlugin {
    // bStats 插件 ID：https://bstats.org/plugin/bukkit/KaleidoscopeCookeryPlugin/32444
    private static final int BSTATS_PLUGIN_ID = 32444;
    private static final String PLACEHOLDER_EXPANSION_CLASS =
            "net.kaleidoscope.cookery.papi.KaleidoscopeCookeryExpansion";

    // 各 region 线程都会读 onEnable 的写入靠 volatile 保证可见
    private static volatile KaleidoscopeCookeryPlugin instance;
    private net.kaleidoscope.cookery.effect.CookeryEffects cookeryEffects;
    private net.kaleidoscope.cookery.item.listener.CookeryConsumeListener cookeryConsumption;
    private net.kaleidoscope.cookery.item.PlacedMealConsumption placedMealConsumption;

    public net.kaleidoscope.cookery.item.PlacedMealConsumption placedMealConsumption() { return placedMealConsumption; }
    private AntiGriefLib antiGrief;
    private Metrics metrics;
    private Object placeholderExpansion;
    private volatile AdvancementTracker advancementTracker;
    private BaoziThrowListener baoziThrows;
    private SteamerTransientBlockListener steamerTransients;
    private volatile CeResourceReadGate sourceCropReadGate;
    private volatile net.kaleidoscope.cookery.block.behavior.SourceCropSupportChecks sourceCropSupportChecks;
    private SourceCropSupportRecovery sourceCropSupportRecovery;

    public SourceCropSupportRecovery sourceCropSupportRecovery() { return sourceCropSupportRecovery; }

    @Override
    public void onLoad() {
        // CE runs this hook before reading packs in either startup mode.
        var engine = net.momirealms.craftengine.core.plugin.CraftEngine.instance();
        engine.beforeEnableTaskRegistry().registerTask(
                net.momirealms.craftengine.core.plugin.compatibility.PluginTask.create(this::registerPackTypes, getName()));
    }

    private void registerPackTypes() {
        ItemIcons.generate(this);
        FoodRecipeManager.registerParsers();
        net.kaleidoscope.cookery.recipe.RiceBowlRecipe.register();
        net.kaleidoscope.cookery.recipe.KitchenKnifeSmithing.register();
        net.kaleidoscope.cookery.recipe.FilledSteamerResult.register();
        MillstoneAnimals.registerParser();
        ItemTags.registerParser();
        FoodGroups.registerParser();
        DishCarriers.registerParser();
        BlockTags.registerParser();
        LootFormulas.register();
        Conditions.register();
        BlockBehaviors.register();
        ItemBehaviors.register();
        FurnitureBehaviors.register();
    }

    @Override
    public void onEnable() {
        instance = this;
        var craftEngine = net.momirealms.craftengine.core.plugin.CraftEngine.instance();
        sourceCropReadGate = new CeResourceReadGate(craftEngine.resourceOperations(),
                () -> isEnabled() && !craftEngine.isDisabled() && !craftEngine.isStopping()
                        && !craftEngine.isEnabling() && !craftEngine.isReloading());
        var supportChecks = new net.kaleidoscope.cookery.block.behavior.SourceCropSupportChecks();
        getServer().getPluginManager().registerEvents(supportChecks, this);
        sourceCropSupportChecks = supportChecks;
        sourceCropSupportRecovery = new SourceCropSupportRecovery(this, sourceCropReadGate);
        getServer().getPluginManager().registerEvents(sourceCropSupportRecovery, this);
        sourceCropSupportRecovery.start();
        net.kaleidoscope.cookery.nms.NativeSickleAccessProvider.registerObserver(this);
        var cookeryCatalog = net.kaleidoscope.cookery.catalog.CookeryCatalog.bundled();
        net.kaleidoscope.cookery.item.CookeryFoodItems.initialize(cookeryCatalog);
        cookeryEffects = new net.kaleidoscope.cookery.effect.CookeryEffects(this);
        placedMealConsumption = new net.kaleidoscope.cookery.item.PlacedMealConsumption(cookeryEffects);
        cookeryConsumption = new net.kaleidoscope.cookery.item.listener.CookeryConsumeListener(this, cookeryEffects);
        getServer().getPluginManager().registerEvents(cookeryEffects, this);
        getServer().getPluginManager().registerEvents(cookeryConsumption, this);
        net.kaleidoscope.cookery.worldgen.VillageLootBridge.register(this);
        getServer().getPluginManager().registerEvents(new net.kaleidoscope.cookery.effect.KitchenEffectEvents(this, cookeryEffects), this);
        warmUpShutdownClasses();
        saveDefaultConfig();
        ConsoleMessages.load(this);
        RecipeMenuConfig.load();
        this.antiGrief = AntiGriefLib.builder(this)
                .ignoreOP(true)
                .bypassPermission("kaleidoscopecookery.antigrief.bypass")
                .build();
        getServer().getPluginManager().registerEvents(new DishCarrierListener(), this);
        getServer().getPluginManager().registerEvents(new CaterpillarListener(), this);
        getServer().getPluginManager().registerEvents(new net.kaleidoscope.cookery.block.listener.OilBlockListener(), this);
        baoziThrows = new BaoziThrowListener(this);
        getServer().getPluginManager().registerEvents(baoziThrows, this);
        getServer().getPluginManager().registerEvents(new MillstoneDamageListener(), this);
        getServer().getPluginManager().registerEvents(new MillstoneAnimalListener(), this);
        getServer().getPluginManager().registerEvents(new MillstonePlaceListener(), this);
        getServer().getPluginManager().registerEvents(new SteamerFallingBlockListener(), this);
        steamerTransients = new SteamerTransientBlockListener(this);
        getServer().getPluginManager().registerEvents(new CustomBlockPlaceProtectionListener(), this);
        getServer().getPluginManager().registerEvents(new net.kaleidoscope.cookery.block.listener.EightImmortalsTableBreakListener(), this);
        getServer().getPluginManager().registerEvents(new net.kaleidoscope.cookery.block.listener.PlacedMealBreakListener(), this);
        getServer().getPluginManager().registerEvents(new FruitBasketCatListener(this), this);
        getServer().getPluginManager().registerEvents(new TrashCanListener(), this);
        if (UniverseSpigotUtil.isUniverseSpigot()) {
            getServer().getPluginManager().registerEvents(new TrashCanLandListener(), this);
        }
        getServer().getPluginManager().registerEvents(new ScarecrowTrampleListener(), this);
        getServer().getPluginManager().registerEvents(new net.kaleidoscope.cookery.block.listener.ScarecrowHitListener(), this);
        getServer().getPluginManager().registerEvents(new PaddyTillListener(), this);
        getServer().getPluginManager().registerEvents(new DisplayTrackingListener(), this);
        getServer().getPluginManager().registerEvents(new LunchBagListener(), this);
        CraftEngineRegistryCheckListener registryCheck = new CraftEngineRegistryCheckListener(this, sourceCropReadGate);
        getServer().getPluginManager().registerEvents(registryCheck, this);
        registryCheck.scheduleSourceCropRebind(true);
        if (FoliaUtil.isFolia()) {
            TrashCanRespawnListener.registerFoliaPackets(this);
        } else {
            TrashCanRespawnListener.registerBukkitEvents(this);
        }
        getServer().getPluginManager().registerEvents(new AnvilTextPrompt(), this);
        registerRecipeCommand();
        getServer().getPluginManager().registerEvents(new AdvancementPlacementListener(), this);
        getServer().getPluginManager().registerEvents(new AdvancementGameplayListener(), this);
        setupAdvancements();
        setupPlaceholders();
        setupMetrics();
        getLogger().info(ConsoleMessages.t("plugin.enabled"));
    }

    @Override
    public void onDisable() {
        var supportChecks = sourceCropSupportChecks;
        if (supportChecks != null) supportChecks.close();
        CeResourceReadGate readGate = sourceCropReadGate;
        if (readGate != null) readGate.invalidate();
        if (sourceCropSupportRecovery != null) sourceCropSupportRecovery.close();
        if (cookeryEffects != null) cookeryEffects.close();
        net.kaleidoscope.cookery.recipe.edit.RecipeEditService.close();
        net.kaleidoscope.cookery.recipe.RecipeLoadRecovery.close();
        net.kaleidoscope.cookery.recipe.FoodRecipeRegistry.instance().close();
        if (steamerTransients != null) steamerTransients.close();
        if (baoziThrows != null) baoziThrows.close();
        closeAdvancements();
        FoliaUtil.shutdown();
        // 关服时把还在垃圾桶里的玩家放出来 还原模式与头盔
        if (FoliaUtil.isFolia()) {
            TrashCanRespawnListener.uninstallAll();
        }
        TrashCanController.releaseAll();
        ScarecrowController.clearIndex();
        MillstoneController.clearAll();
        SteamerBehavior.clearAll();
        FruitBasketCatGoal.clearAll();
        FruitBasketController.clearIndex();
        ItemDisplaySet.clearAll();
        AnvilTextPrompt.clearAll();
        PlacementGuard.clear();
        unregisterPlaceholders();
    }

    private void warmUpShutdownClasses() {
        UUIDUtils.uuidToIntArray(new UUID(0L, 0L));
        BlockEntityNbt.itemTag(Item.empty());
    }

    private void registerRecipeCommand() {
        PluginCommand command = getCommand("kcrecipe");
        if (command == null) {
            getLogger().warning("plugin.yml 缺少 kcrecipe 指令定义 食谱菜单无法使用");
            return;
        }
        RecipeCommand executor = new RecipeCommand();
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    // 根据配置决定是否启用 bStats 匿名统计（config.yml 中 metrics.enabled，默认 true）
    private void setupMetrics() {
        if (getConfig().getBoolean("metrics.enabled", true)) {
            this.metrics = new Metrics(this, BSTATS_PLUGIN_ID);
        } else {
            getLogger().info(ConsoleMessages.t("metrics.disabled"));
        }
    }

    private void setupPlaceholders() {
        if (!getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return;
        }
        try {
            Class<?> expansionClass = Class.forName(
                    PLACEHOLDER_EXPANSION_CLASS,
                    true,
                    KaleidoscopeCookeryPlugin.class.getClassLoader());
            Object expansion = expansionClass
                    .getConstructor(KaleidoscopeCookeryPlugin.class)
                    .newInstance(this);
            Object registered = expansionClass.getMethod("register").invoke(expansion);
            if (Boolean.TRUE.equals(registered)) {
                this.placeholderExpansion = expansion;
                getLogger().info("Registered PlaceholderAPI expansion: kaleidoscopecookery");
            } else {
                getLogger().warning("PlaceholderAPI expansion registration returned false.");
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            getLogger().warning("Failed to register PlaceholderAPI expansion: " + e.getMessage());
        }
    }

    private void setupAdvancements() {
        if (advancementTracker != null || !getConfig().getBoolean("advancements.enabled", true)
                || !getServer().getPluginManager().isPluginEnabled("UltimateAdvancementAPI")) return;
        try {
            advancementTracker = (AdvancementTracker) Class.forName(
                    "net.kaleidoscope.cookery.advancement.UltimateAdvancementIntegration", true, getClassLoader())
                    .getConstructor(KaleidoscopeCookeryPlugin.class).newInstance(this);
        } catch (ReflectiveOperationException | LinkageError exception) {
            getLogger().warning("无法接入 UltimateAdvancementAPI：" + exception.getMessage());
        }
    }

    public void reloadAdvancements() {
        if (!getConfig().getBoolean("advancements.enabled", true)) {
            closeAdvancements();
            return;
        }
        setupAdvancements();
        if (advancementTracker != null) {
            try {
                advancementTracker.reload();
            } catch (RuntimeException | LinkageError exception) {
                getLogger().log(java.util.logging.Level.WARNING, "森罗厨房成就注册失败", exception);
                closeAdvancements();
            }
        }
    }

    public void recordAdvancementEvent(org.bukkit.entity.Player player, String event) {
        AdvancementTracker tracker = advancementTracker;
        if (tracker != null) tracker.recordEvent(player, event);
    }

    private void closeAdvancements() {
        AdvancementTracker tracker = advancementTracker;
        advancementTracker = null;
        if (tracker != null) {
            try { tracker.close(); }
            catch (RuntimeException | LinkageError exception) {
                getLogger().warning("关闭成就集成失败：" + exception.getMessage());
            }
        }
    }

    private void unregisterPlaceholders() {
        if (placeholderExpansion == null) {
            return;
        }
        try {
            placeholderExpansion.getClass().getMethod("unregister").invoke(placeholderExpansion);
        } catch (ReflectiveOperationException | LinkageError e) {
            getLogger().warning("Failed to unregister PlaceholderAPI expansion: " + e.getMessage());
        } finally {
            placeholderExpansion = null;
        }
    }

    public static KaleidoscopeCookeryPlugin instance() {
        return instance;
    }

    public CeResourceReadGate sourceCropReadGate() { return sourceCropReadGate; }

    public net.kaleidoscope.cookery.block.behavior.SourceCropSupportChecks sourceCropSupportChecks() {
        return sourceCropSupportChecks;
    }

    public static CeResourceReadGate.Guard tryEnterSourceCropResources() {
        KaleidoscopeCookeryPlugin plugin = instance();
        if (plugin == null || !plugin.isEnabled()) return null;
        CeResourceReadGate gate = plugin.sourceCropReadGate();
        return gate == null ? null : gate.tryEnter().guard();
    }

    public net.kaleidoscope.cookery.item.listener.CookeryConsumeListener cookeryConsumption() {
        return cookeryConsumption;
    }

    public static AntiGriefLib antiGrief() {
        return instance.antiGrief;
    }
}
