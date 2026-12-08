package net.kaleidoscope.doll;

import net.kaleidoscope.series.InteractiveFurniture;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import org.bukkit.entity.Player;

public final class ComputerController extends InteractiveFurniture {
    private final DollPlugin dolls;

    public ComputerController(Furniture furniture, DollPlugin plugin) { super(furniture, plugin); dolls = plugin; }
    @Override protected void interact(Player player) {
        try (var guard = plugin.tryEnterResources()) {
            if (guard == null) { player.sendMessage("资源正在重载，请稍后再试。"); return; }
            dolls.openComputer(player, 0, this::accessible);
        }
    }
}
