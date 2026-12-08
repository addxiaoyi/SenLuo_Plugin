package net.kaleidoscope.cookery.block.behavior;

import net.momirealms.craftengine.proxy.minecraft.server.level.ServerLevelProxy;

/** Single entry point for recognising a native server level. */
final class ServerLevels {
    private ServerLevels() {}

    static boolean isServerLevel(Object level) {
        return ServerLevelProxy.CLASS.isInstance(level);
    }
}
