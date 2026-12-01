package net.enderirt.vanillamapenhance.map;

import org.jspecify.annotations.Nullable;

/**
 * Active map rendering profile for {@code MapItem#update}.
 * Uses {@link #getDefaultMode()} unless temporarily overridden on the current thread via {@link #runWith}.
 */
public enum MapRenderMode {
    ENHANCED,
    VANILLA;

    private static volatile MapRenderMode defaultMode = ENHANCED;
    private static final ThreadLocal<@Nullable MapRenderMode> OVERRIDE = new ThreadLocal<>();

    public static MapRenderMode getDefaultMode() {
        return defaultMode;
    }

    public static void setDefaultMode(MapRenderMode mode) {
        defaultMode = mode;
    }

    public static MapRenderMode current() {
        MapRenderMode override = OVERRIDE.get();
        return override != null ? override : defaultMode;
    }

    public static void runWith(MapRenderMode mode, Runnable action) {
        MapRenderMode previous = OVERRIDE.get();
        OVERRIDE.set(mode);
        try {
            action.run();
        } finally {
            if (previous == null) {
                OVERRIDE.remove();
            } else {
                OVERRIDE.set(previous);
            }
        }
    }
}
