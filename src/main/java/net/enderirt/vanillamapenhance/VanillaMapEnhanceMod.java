package net.enderirt.vanillamapenhance;

import net.enderirt.vanillamapenhance.debug.DebugCommonBootstrap;
import net.enderirt.vanillamapenhance.height.MapHeightSync;
import net.enderirt.vanillamapenhance.map.MapColorConfig;
import net.enderirt.vanillamapenhance.map.MapServerSettings;
import net.enderirt.vanillamapenhance.mapbook.MapTileRepainter;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.enderirt.vanillamapenhance.registry.ModDataComponents;
import net.enderirt.vanillamapenhance.registry.ModItems;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ServiceLoader;

public class VanillaMapEnhanceMod implements ModInitializer {
    public static final String MOD_ID = "vanilla_map_enhance";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModDataComponents.register();
        ModItems.register();
        MapBookNetwork.registerPayloads();
        MapColorConfig.register();
        MapServerSettings.register();
        MapHeightSync.register();
        MapTileRepainter.register();
        ServiceLoader.load(DebugCommonBootstrap.class).forEach(DebugCommonBootstrap::onInitialize);
        LOGGER.info("Initialized {}", MOD_ID);
    }
}
