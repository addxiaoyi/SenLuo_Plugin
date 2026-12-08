package net.kaleidoscope.series;

import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Refreshes derived CE item templates and republishes the resource gate after each CraftEngine reload. */
final class SeriesResourceReloadListener implements Listener {
    private final SeriesResourceGate gate;

    SeriesResourceReloadListener(SeriesResourceGate gate) { this.gate = gate; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void reload(CraftEngineReloadEvent event) {
        gate.invalidate();
        Items.clearCache();
        gate.schedulePublish();
    }
}
