package net.enderirt.vanillamapenhance.debug;

/**
 * Optional ServiceLoader entrypoint for debug-only common/server tools.
 * No implementation is packaged in standard release builds.
 */
public interface DebugCommonBootstrap {
    void onInitialize();
}
