package dev.xcrafttm.xcframe.paper;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import org.bukkit.plugin.java.JavaPlugin;

public final class XCFramePlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        getSLF4JLogger().info("{} {} enabled (protocol {})",
                XCFrameConstants.NAME, getPluginMeta().getVersion(), XCFrameConstants.PROTOCOL_VERSION);
    }

    @Override
    public void onDisable() {
        getSLF4JLogger().info("{} disabled", XCFrameConstants.NAME);
    }
}
