package net.enderirt.vanillamapenhance.debug;

import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;

public class DebugCommonInit implements DebugCommonBootstrap {
    @Override
    public void onInitialize() {
        DebugItems.register();
        DebugNetwork.registerPayloads();
        MasterTileScanner.register();
        DebugCommands.register();
        VanillaMapEnhanceMod.LOGGER.info("Initialized {} debug tools", VanillaMapEnhanceMod.MOD_ID);
    }
}
