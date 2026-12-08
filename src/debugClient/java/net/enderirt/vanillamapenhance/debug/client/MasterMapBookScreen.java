package net.enderirt.vanillamapenhance.debug.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.enderirt.vanillamapenhance.client.mapbook.MapBookScreen;
import net.enderirt.vanillamapenhance.debug.DebugNetwork;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.enderirt.vanillamapenhance.mapbook.MapTileEntry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.NonNull;

import java.util.HashSet;
import java.util.Set;

/**
 * Interactive debug world map screen for {@code MasterMapBookItem}:
 * <ul>
 *   <li>{@code Ctrl + Left Click}: teleport to clicked world coordinates.</li>
 *   <li>{@code Ctrl + Right Click/Drag}: paint 128x128 tiles to force-scan and load them live.</li>
 * </ul>
 * Mouse buttons use the SDL numbering of Minecraft 26.x ({@link InputConstants#MOUSE_BUTTON_LEFT} = 1,
 * {@link InputConstants#MOUSE_BUTTON_RIGHT} = 3).
 */
public class MasterMapBookScreen extends MapBookScreen {
    private static final int PENDING_FILL_COLOR = 0x3338BDF8;
    private static final int HOVER_FILL_COLOR = 0x3322D3EE;
    private static final int HOVER_BORDER_COLOR = 0xFF38BDF8;

    private final Set<Long> pendingTiles = new HashSet<>();
    private long lastPaintedKey = Long.MIN_VALUE;
    private int tickCounter = 0;

    public MasterMapBookScreen(int bookId) {
        super(bookId);
    }

    @Override
    public void tick() {
        super.tick();
        this.tickCounter++;
        if (this.tickCounter % 4 == 0) {
            refreshTileWidgets();
            for (MapTileEntry entry : this.dimensionTiles) {
                long key = MapGridMath.packGridKey(
                        MapGridMath.toGridCoord(entry.data().centerX),
                        MapGridMath.toGridCoord(entry.data().centerZ)
                );
                this.pendingTiles.remove(key);
            }
        }
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent click, boolean doubled) {
        if (click.button() == InputConstants.MOUSE_BUTTON_LEFT && click.hasControlDown()) {
            int worldX = Mth.floor(screenToWorldX(click.x()));
            int worldZ = Mth.floor(screenToWorldZ(click.y()));
            if (ClientPlayNetworking.canSend(DebugNetwork.MasterTeleportPayload.TYPE)) {
                ClientPlayNetworking.send(new DebugNetwork.MasterTeleportPayload(worldX, worldZ));
                this.onClose();
                return true;
            }
        }
        if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT && click.hasControlDown()) {
            paintTileAtScreen(click.x(), click.y());
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent click, double deltaX, double deltaY) {
        if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT && click.hasControlDown()) {
            paintTileAtScreen(click.x(), click.y());
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent click) {
        if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            this.lastPaintedKey = Long.MIN_VALUE;
        }
        return super.mouseReleased(click);
    }

    private void paintTileAtScreen(double screenX, double screenY) {
        int worldX = Mth.floor(screenToWorldX(screenX));
        int worldZ = Mth.floor(screenToWorldZ(screenY));
        int gridX = MapGridMath.toGridCoord(worldX);
        int gridZ = MapGridMath.toGridCoord(worldZ);
        long key = MapGridMath.packGridKey(gridX, gridZ);
        if (key == this.lastPaintedKey) {
            return;
        }
        this.lastPaintedKey = key;
        if (ClientPlayNetworking.canSend(DebugNetwork.MasterScanTilePayload.TYPE)) {
            this.pendingTiles.add(key);
            ClientPlayNetworking.send(new DebugNetwork.MasterScanTilePayload(this.bookId, gridX, gridZ));
        }
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();

        for (long key : this.pendingTiles) {
            int gx = (int) (key >> 32);
            int gz = (int) key;
            drawGridCellOverlay(graphics, gx, gz, PENDING_FILL_COLOR, false);
        }

        if (this.minecraft != null && this.minecraft.hasControlDown()) {
            int gridX = MapGridMath.toGridCoord(Mth.floor(screenToWorldX(mouseX)));
            int gridZ = MapGridMath.toGridCoord(Mth.floor(screenToWorldZ(mouseY)));
            drawGridCellOverlay(graphics, gridX, gridZ, HOVER_FILL_COLOR, true);
        }

        Component hint = Component.translatable("gui.vanilla_map_enhance_debug.master_hint");
        int hintWidth = this.font.width(hint);
        graphics.fill(8, 8, 16 + hintWidth, 22, LABEL_BG_COLOR);
        graphics.text(this.font, hint, 12, 11, LABEL_TEXT_COLOR, true);
    }

    private void drawGridCellOverlay(GuiGraphicsExtractor graphics, int gridX, int gridZ, int fillColor, boolean border) {
        int minWorldX = MapGridMath.gridToCenter(gridX) - MapGridMath.TILE_HALF;
        int minWorldZ = MapGridMath.gridToCenter(gridZ) - MapGridMath.TILE_HALF;
        int x0 = Mth.floor(worldToScreenX(minWorldX));
        int y0 = Mth.floor(worldToScreenY(minWorldZ));
        int x1 = Mth.ceil(worldToScreenX(minWorldX + MapGridMath.TILE_SIZE));
        int y1 = Mth.ceil(worldToScreenY(minWorldZ + MapGridMath.TILE_SIZE));

        if (x1 < 0 || x0 > this.width || y1 < 0 || y0 > this.height) {
            return;
        }
        graphics.fill(x0, y0, x1, y1, fillColor);
        if (border) {
            graphics.fill(x0, y0, x1, y0 + 1, HOVER_BORDER_COLOR);
            graphics.fill(x0, y1 - 1, x1, y1, HOVER_BORDER_COLOR);
            graphics.fill(x0, y0, x0 + 1, y1, HOVER_BORDER_COLOR);
            graphics.fill(x1 - 1, y0, x1, y1, HOVER_BORDER_COLOR);
        }
    }
}
