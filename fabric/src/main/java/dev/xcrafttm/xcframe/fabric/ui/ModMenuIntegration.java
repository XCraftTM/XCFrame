package dev.xcrafttm.xcframe.fabric.ui;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;

/** Mod Menu entry point. Only loaded when Mod Menu is installed. */
public final class ModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new ConfigScreen(parent, XCFrameClient.get().config());
    }
}
