package net.enderirt.vanillamapenhance.client.parallax;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.enderirt.vanillamapenhance.map.MapColorConfig;
import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Persists client-side 2.5D parallax settings in {@code config/vanilla_map_enhance/client_settings.json}
 * and holds the server-synced {@link MapRenderMode} state for the settings UI.
 */
public final class MapClientSettings {
    public static final MapClientSettings INSTANCE = new MapClientSettings();

    /** Parallax depth, in map pixels of shift per block of height at full tilt. */
    public static final float MIN_DEPTH = 0.1f;
    public static final float MAX_DEPTH = 1.0f;
    public static final float DEFAULT_DEPTH = 0.45f;
    public static final float DEFAULT_RELIEF_SHADING = 0.35f;
    public static final float MIN_CONTOUR_OPACITY = 0.15f;
    public static final float MAX_CONTOUR_OPACITY = 1.0f;
    public static final float DEFAULT_CONTOUR_OPACITY = 0.55f;

    public enum ContourInterval {
        OFF(0, "off", "gui.vanilla_map_enhance.settings.contour.off"),
        STEP_8(8, "8", "gui.vanilla_map_enhance.settings.contour.step"),
        STEP_16(16, "16", "gui.vanilla_map_enhance.settings.contour.step"),
        STEP_32(32, "32", "gui.vanilla_map_enhance.settings.contour.step");

        public final int blocks;
        public final String id;
        public final String translationKey;

        ContourInterval(int blocks, String id, String translationKey) {
            this.blocks = blocks;
            this.id = id;
            this.translationKey = translationKey;
        }

        public ContourInterval next() {
            ContourInterval[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }

        public static ContourInterval fromId(String id) {
            for (ContourInterval value : values()) {
                if (value.id.equals(id)) {
                    return value;
                }
            }
            return OFF;
        }
    }

    private static final String FILE_NAME = "client_settings.json";
    /** Version 2 changed the depth unit and the default anchor to sea level. */
    private static final int SETTINGS_VERSION = 2;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public enum PomQuality {
        FAST("fast", "gui.vanilla_map_enhance.settings.quality.fast"),
        BALANCED("balanced", "gui.vanilla_map_enhance.settings.quality.balanced"),
        HIGH("high", "gui.vanilla_map_enhance.settings.quality.high");

        public final String id;
        public final String translationKey;

        PomQuality(String id, String translationKey) {
            this.id = id;
            this.translationKey = translationKey;
        }

        public PomQuality next() {
            PomQuality[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }

        public static PomQuality fromId(String id) {
            for (PomQuality value : values()) {
                if (value.id.equals(id)) {
                    return value;
                }
            }
            return BALANCED;
        }
    }

    public enum ReliefStyle {
        /** Interpolated heights: slopes and cliffs blend smoothly. */
        SMOOTH("smooth", "gui.vanilla_map_enhance.settings.style.smooth"),
        /** Every map pixel is a column of whole blocks with shaded walls, layer by layer. */
        BLOCKY("blocky", "gui.vanilla_map_enhance.settings.style.blocky");

        public final String id;
        public final String translationKey;

        ReliefStyle(String id, String translationKey) {
            this.id = id;
            this.translationKey = translationKey;
        }

        public ReliefStyle next() {
            ReliefStyle[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }

        public static ReliefStyle fromId(String id) {
            for (ReliefStyle value : values()) {
                if (value.id.equals(id)) {
                    return value;
                }
            }
            return SMOOTH;
        }
    }

    public enum RefHeightMode {
        PLAYER_Y("player_y", "gui.vanilla_map_enhance.settings.ref.player"),
        SEA_LEVEL("sea_level", "gui.vanilla_map_enhance.settings.ref.sea_level");

        public final String id;
        public final String translationKey;

        RefHeightMode(String id, String translationKey) {
            this.id = id;
            this.translationKey = translationKey;
        }

        public RefHeightMode next() {
            RefHeightMode[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }

        public static RefHeightMode fromId(String id) {
            for (RefHeightMode value : values()) {
                if (value.id.equals(id)) {
                    return value;
                }
            }
            return SEA_LEVEL;
        }
    }

    public enum ViewMode {
        /** The view leans toward the mouse cursor. */
        MOUSE("mouse", "gui.vanilla_map_enhance.settings.view.mouse"),
        /** A constant oblique view from the south: terrain leans north, like a classic relief map. */
        FIXED("fixed", "gui.vanilla_map_enhance.settings.view.fixed");

        public final String id;
        public final String translationKey;

        ViewMode(String id, String translationKey) {
            this.id = id;
            this.translationKey = translationKey;
        }

        public ViewMode next() {
            ViewMode[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }

        public static ViewMode fromId(String id) {
            for (ViewMode value : values()) {
                if (value.id.equals(id)) {
                    return value;
                }
            }
            return MOUSE;
        }
    }

    private boolean parallaxEnabled = true;
    private float parallaxDepth = DEFAULT_DEPTH;
    private PomQuality pomQuality = PomQuality.BALANCED;
    private ReliefStyle reliefStyle = ReliefStyle.SMOOTH;
    private float reliefShading = DEFAULT_RELIEF_SHADING;
    private RefHeightMode refHeightMode = RefHeightMode.SEA_LEVEL;
    private ViewMode viewMode = ViewMode.MOUSE;
    private boolean invertTilt = false;
    private ContourInterval contourInterval = ContourInterval.OFF;
    private float contourOpacity = DEFAULT_CONTOUR_OPACITY;
    private boolean showCoordinates = true;

    // Runtime state synchronized from the active server
    private MapRenderMode serverRenderMode = MapRenderMode.ENHANCED;
    private boolean canEditServerRenderMode = false;

    private MapClientSettings() {
    }

    public boolean isParallaxEnabled() {
        return this.parallaxEnabled;
    }

    public void setParallaxEnabled(boolean enabled) {
        this.parallaxEnabled = enabled;
    }

    /** Map pixels of shift per block of height above the anchor, at full tilt. */
    public float parallaxDepth() {
        return this.parallaxDepth;
    }

    public void setParallaxDepth(float depth) {
        this.parallaxDepth = Math.clamp(depth, MIN_DEPTH, MAX_DEPTH);
    }

    public PomQuality pomQuality() {
        return this.pomQuality;
    }

    public void setPomQuality(PomQuality quality) {
        this.pomQuality = quality;
    }

    public ReliefStyle reliefStyle() {
        return this.reliefStyle;
    }

    public void setReliefStyle(ReliefStyle style) {
        this.reliefStyle = style;
    }

    public float reliefShading() {
        return this.reliefShading;
    }

    public void setReliefShading(float shading) {
        this.reliefShading = Math.clamp(shading, 0.0f, 1.0f);
    }

    public RefHeightMode refHeightMode() {
        return this.refHeightMode;
    }

    public void setRefHeightMode(RefHeightMode mode) {
        this.refHeightMode = mode;
    }

    public ViewMode viewMode() {
        return this.viewMode;
    }

    public void setViewMode(ViewMode mode) {
        this.viewMode = mode;
    }

    /** In {@link ViewMode#MOUSE}, makes high terrain move away from the cursor instead of toward it. */
    public boolean invertTilt() {
        return this.invertTilt;
    }

    public void setInvertTilt(boolean invert) {
        this.invertTilt = invert;
    }

    public ContourInterval contourInterval() {
        return this.contourInterval;
    }

    public void setContourInterval(ContourInterval interval) {
        this.contourInterval = interval;
    }

    public float contourOpacity() {
        return this.contourOpacity;
    }

    public void setContourOpacity(float opacity) {
        this.contourOpacity = Math.clamp(opacity, MIN_CONTOUR_OPACITY, MAX_CONTOUR_OPACITY);
    }

    public boolean showCoordinates() {
        return this.showCoordinates;
    }

    public void setShowCoordinates(boolean show) {
        this.showCoordinates = show;
    }

    public MapRenderMode serverRenderMode() {
        return this.serverRenderMode;
    }

    public boolean canEditServerRenderMode() {
        return this.canEditServerRenderMode;
    }

    public void updateServerRenderMode(boolean enhanced, boolean canEdit) {
        this.serverRenderMode = enhanced ? MapRenderMode.ENHANCED : MapRenderMode.VANILLA;
        this.canEditServerRenderMode = canEdit;
    }

    public void resetServerState() {
        this.serverRenderMode = MapRenderMode.ENHANCED;
        this.canEditServerRenderMode = false;
    }

    public void resetClientDefaults() {
        this.parallaxEnabled = true;
        this.parallaxDepth = DEFAULT_DEPTH;
        this.pomQuality = PomQuality.BALANCED;
        this.reliefStyle = ReliefStyle.SMOOTH;
        this.reliefShading = DEFAULT_RELIEF_SHADING;
        this.refHeightMode = RefHeightMode.SEA_LEVEL;
        this.viewMode = ViewMode.MOUSE;
        this.invertTilt = false;
        this.contourInterval = ContourInterval.OFF;
        this.contourOpacity = DEFAULT_CONTOUR_OPACITY;
        this.showCoordinates = true;
    }

    public void load() {
        Path path = MapColorConfig.configDir().resolve(FILE_NAME);
        if (!Files.exists(path)) {
            save();
            return;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject obj = parsed.getAsJsonObject();
            boolean current = obj.has("settings_version")
                    && obj.get("settings_version").isJsonPrimitive()
                    && obj.get("settings_version").getAsInt() >= SETTINGS_VERSION;
            if (obj.has("parallax_enabled") && obj.get("parallax_enabled").isJsonPrimitive()) {
                this.parallaxEnabled = obj.get("parallax_enabled").getAsBoolean();
            }
            // "parallax_strength" (old unit: fraction of the whole world height) is ignored on purpose
            if (obj.has("parallax_depth") && obj.get("parallax_depth").isJsonPrimitive()) {
                setParallaxDepth(obj.get("parallax_depth").getAsFloat());
            }
            if (obj.has("pom_quality") && obj.get("pom_quality").isJsonPrimitive()) {
                this.pomQuality = PomQuality.fromId(obj.get("pom_quality").getAsString().toLowerCase(Locale.ROOT));
            }
            if (obj.has("relief_style") && obj.get("relief_style").isJsonPrimitive()) {
                this.reliefStyle = ReliefStyle.fromId(obj.get("relief_style").getAsString().toLowerCase(Locale.ROOT));
            }
            if (obj.has("relief_shading") && obj.get("relief_shading").isJsonPrimitive()) {
                setReliefShading(obj.get("relief_shading").getAsFloat());
            }
            // Older files saved the previous default (player Y); let them pick up sea level
            if (current && obj.has("ref_height_mode") && obj.get("ref_height_mode").isJsonPrimitive()) {
                this.refHeightMode = RefHeightMode.fromId(obj.get("ref_height_mode").getAsString().toLowerCase(Locale.ROOT));
            }
            if (obj.has("view_mode") && obj.get("view_mode").isJsonPrimitive()) {
                this.viewMode = ViewMode.fromId(obj.get("view_mode").getAsString().toLowerCase(Locale.ROOT));
            }
            if (obj.has("invert_tilt") && obj.get("invert_tilt").isJsonPrimitive()) {
                this.invertTilt = obj.get("invert_tilt").getAsBoolean();
            }
            if (obj.has("contour_interval") && obj.get("contour_interval").isJsonPrimitive()) {
                this.contourInterval = ContourInterval.fromId(obj.get("contour_interval").getAsString().toLowerCase(Locale.ROOT));
            }
            if (obj.has("contour_opacity") && obj.get("contour_opacity").isJsonPrimitive()) {
                setContourOpacity(obj.get("contour_opacity").getAsFloat());
            }
            if (obj.has("show_coordinates") && obj.get("show_coordinates").isJsonPrimitive()) {
                this.showCoordinates = obj.get("show_coordinates").getAsBoolean();
            }
        } catch (IOException | RuntimeException e) {
            VanillaMapEnhanceMod.LOGGER.warn("Could not read {}, using defaults", path, e);
        }
    }

    public void save() {
        Path dir = MapColorConfig.configDir();
        Path path = dir.resolve(FILE_NAME);
        JsonObject obj = new JsonObject();
        obj.addProperty("settings_version", SETTINGS_VERSION);
        obj.addProperty("parallax_enabled", this.parallaxEnabled);
        obj.addProperty("parallax_depth", this.parallaxDepth);
        obj.addProperty("pom_quality", this.pomQuality.id);
        obj.addProperty("relief_style", this.reliefStyle.id);
        obj.addProperty("relief_shading", this.reliefShading);
        obj.addProperty("ref_height_mode", this.refHeightMode.id);
        obj.addProperty("view_mode", this.viewMode.id);
        obj.addProperty("invert_tilt", this.invertTilt);
        obj.addProperty("contour_interval", this.contourInterval.id);
        obj.addProperty("contour_opacity", this.contourOpacity);
        obj.addProperty("show_coordinates", this.showCoordinates);
        try {
            Files.createDirectories(dir);
            Files.writeString(path, GSON.toJson(obj) + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            VanillaMapEnhanceMod.LOGGER.warn("Could not save {}", path, e);
        }
    }
}
