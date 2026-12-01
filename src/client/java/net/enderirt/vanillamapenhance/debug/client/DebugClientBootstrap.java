package net.enderirt.vanillamapenhance.debug.client;

/**
 * Optional ServiceLoader entrypoint for debug-only client tools.
 * No implementation is packaged in standard release builds.
 */
public interface DebugClientBootstrap {
    void onInitializeClient();
}
