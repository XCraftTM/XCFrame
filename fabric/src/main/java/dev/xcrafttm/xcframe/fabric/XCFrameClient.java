package dev.xcrafttm.xcframe.fabric;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class XCFrameClient implements ClientModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger(XCFrameConstants.NAME);

    @Override
    public void onInitializeClient() {
        String version = FabricLoader.getInstance().getModContainer(XCFrameConstants.NAMESPACE)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        LOGGER.info("{} {} loaded (protocol {})", XCFrameConstants.NAME, version, XCFrameConstants.PROTOCOL_VERSION);
    }
}
